import { Plugin } from "@opencode/plugin"
import { appendFileSync, mkdirSync, readFileSync, writeFileSync } from "node:fs"
import { join } from "node:path"

const PLUGIN_ID = "seedfinder-fallback"

const DEFAULT_CONFIG = {
  enabled: true,
  allow_paid_fallbacks: false,
  cooldown_seconds: 900,
  retry_on_errors: [401, 402, 403, 408, 409, 425, 429, 500, 502, 503, 504, 529],
  retryable_error_patterns: [],
  fallback_models: [],
  agents: {},
}

// Shared between hook registrations in this process. The on-disk ledger keeps
// cooldowns and session originals across all plugin instances and reloads.
const handledEvents = new WeakSet()
const promptLocks = new Set()

function parseModel(value) {
  if (!value) return undefined
  if (typeof value === "object") {
    const providerID = value.providerID ?? value.provider
    const id = value.id ?? value.modelID ?? value.model
    if (!providerID || !id) return undefined
    const variant = value.variant && String(value.variant) !== "default" ? String(value.variant) : undefined
    return { providerID: String(providerID), id: String(id), ...(variant ? { variant } : {}) }
  }
  if (typeof value !== "string") return undefined
  const slash = value.indexOf("/")
  if (slash <= 0) return undefined
  const providerID = value.slice(0, slash)
  let rest = value.slice(slash + 1)
  let variant
  const hash = rest.indexOf("#")
  if (hash >= 0) {
    variant = rest.slice(hash + 1)
    rest = rest.slice(0, hash)
  }
  if (!rest) return undefined
  if (variant === "default") variant = undefined
  return { providerID, id: rest, ...(variant ? { variant } : {}) }
}

function formatModel(model) {
  return `${model.providerID}/${model.id}${model.variant ? "#" + model.variant : ""}`
}

function modelKey(model) {
  return `${model.providerID}/${model.id}`
}

function sameModel(a, b) {
  if (!a || !b) return false
  return a.providerID === b.providerID && a.id === b.id && (!a.variant || !b.variant || a.variant === b.variant)
}

export default Plugin.define({
  id: PLUGIN_ID,
  async setup(ctx) {
    const directory = ctx.location.directory
    const opencodeDir = join(directory, ".opencode")
    const configFile = join(opencodeDir, "opencode-fallback.json")
    const stateDir = join(opencodeDir, "fallback")
    const stateFile = join(stateDir, "state.json")
    const logFile = join(stateDir, "events.log")

    let config
    try {
      const parsed = JSON.parse(readFileSync(configFile, "utf8"))
      config = { ...DEFAULT_CONFIG, ...parsed, agents: parsed.agents && typeof parsed.agents === "object" ? parsed.agents : {} }
    } catch (error) {
      try {
        mkdirSync(stateDir, { recursive: true })
        appendFileSync(logFile, JSON.stringify({ ts: new Date().toISOString(), event: "config-error", directory, error: String(error) }) + "\n")
      } catch {}
      config = { ...DEFAULT_CONFIG, enabled: false }
    }
    if (!config.enabled) return

    const cooldownMs = Number(config.cooldown_seconds) > 0 ? Number(config.cooldown_seconds) * 1000 : 900_000
    const retryStatuses = new Set(Array.isArray(config.retry_on_errors) ? config.retry_on_errors.map(Number) : [])
    const extraPatterns = []
    for (const source of Array.isArray(config.retryable_error_patterns) ? config.retryable_error_patterns : []) {
      try {
        extraPatterns.push(new RegExp(source, "i"))
      } catch {}
    }

    function log(event, data = {}) {
      try {
        mkdirSync(stateDir, { recursive: true })
        appendFileSync(logFile, JSON.stringify({ ts: new Date().toISOString(), event, ...data }) + "\n")
      } catch {}
    }

    function readState() {
      try {
        const raw = JSON.parse(readFileSync(stateFile, "utf8"))
        if (!raw || typeof raw !== "object") return { cooldowns: {}, sessions: {} }
        return {
          cooldowns: raw.cooldowns && typeof raw.cooldowns === "object" ? raw.cooldowns : {},
          sessions: raw.sessions && typeof raw.sessions === "object" ? raw.sessions : {},
        }
      } catch {
        return { cooldowns: {}, sessions: {} }
      }
    }

    function writeState(state) {
      try {
        mkdirSync(stateDir, { recursive: true })
        writeFileSync(stateFile, JSON.stringify(state, null, 2))
      } catch {}
    }

    function pruneState(state, now = Date.now()) {
      let changed = false
      for (const [key, failedAt] of Object.entries(state.cooldowns)) {
        if (typeof failedAt !== "number" || now - failedAt >= cooldownMs) {
          delete state.cooldowns[key]
          changed = true
        }
      }
      return changed
    }

    function isCoolingDown(state, model, now = Date.now()) {
      if (!model) return false
      const failedAt = state.cooldowns[modelKey(model)]
      return typeof failedAt === "number" && now - failedAt < cooldownMs
    }

    function markFailed(model) {
      const state = readState()
      state.cooldowns[modelKey(model)] = Date.now()
      pruneState(state)
      writeState(state)
    }

    // Hard guard: only free/included models may be chosen as fallbacks unless
    // the project config explicitly opts in to paid models.
    function isAllowedCandidate(model) {
      if (config.allow_paid_fallbacks === true) return true
      if (model.providerID === "opencode") return model.id.endsWith("-free") || model.id === "big-pickle"
      if (model.providerID === "openrouter") return model.id.endsWith(":free")
      if (model.providerID === "google") return model.id.startsWith("gemini-")
      return false
    }

    function chainForAgent(agentName) {
      const name = String(agentName ?? "").trim()
      const agents = config.agents || {}
      const agentConfig = agents[name] ?? agents[name.toLowerCase()]
      const configured = agentConfig && Array.isArray(agentConfig.fallback_models) ? agentConfig.fallback_models : []
      const refs = configured.length > 0 ? configured : Array.isArray(config.fallback_models) ? config.fallback_models : []
      const chain = []
      for (const ref of refs) {
        const model = parseModel(ref)
        if (model) chain.push(model)
      }
      return chain
    }

    function agentDefaults(agentName) {
      const name = String(agentName ?? "").trim()
      const agents = config.agents || {}
      const agentConfig = agents[name] ?? agents[name.toLowerCase()]
      return agentConfig && typeof agentConfig.model === "string" ? parseModel(agentConfig.model) : undefined
    }

    async function inventoryMap() {
      try {
        const result = await ctx.model.list()
        const data = result && Array.isArray(result.data) ? result.data : Array.isArray(result) ? result : undefined
        if (!data) return undefined
        const map = new Map()
        for (const item of data) {
          if (!item || item.enabled === false) continue
          const id = item.modelID ?? item.id
          if (!item.providerID || !id) continue
          map.set(`${item.providerID}/${id}`, Array.isArray(item.variants) ? new Set(item.variants.map((v) => v?.id ?? v)) : new Set())
        }
        return map
      } catch {
        return undefined
      }
    }

    function available(model, inventory) {
      if (!inventory) return true
      const variants = inventory.get(modelKey(model))
      if (variants === undefined) return false
      if (!model.variant) return true
      return variants.has(model.variant)
    }

    function chooseNext(agentName, failedModel, inventory, state) {
      const chain = chainForAgent(agentName)
      const skippedPaid = []
      const skippedCooling = []
      const candidates = []
      for (const candidate of chain) {
        if (failedModel && sameModel(candidate, failedModel)) continue
        if (!isAllowedCandidate(candidate)) {
          skippedPaid.push(formatModel(candidate))
          continue
        }
        if (isCoolingDown(state, candidate)) {
          skippedCooling.push(formatModel(candidate))
          continue
        }
        if (!available(candidate, inventory)) continue
        candidates.push(candidate)
      }
      if (candidates.length === 0) return { model: undefined, skippedPaid, skippedCooling }
      const first = candidates[0]
      if (failedModel) {
        const independent = candidates.find((candidate) => candidate.providerID !== failedModel.providerID)
        if (independent) return { model: independent, skippedPaid, skippedCooling, preferredProvider: true }
      }
      return { model: first, skippedPaid, skippedCooling }
    }

    function errorText(error) {
      if (!error) return ""
      if (typeof error === "string") return error.toLowerCase()
      const parts = []
      if (error.type) parts.push(String(error.type))
      if (error.message) parts.push(String(error.message))
      if (error.status !== undefined) parts.push(String(error.status))
      try {
        parts.push(JSON.stringify(error))
      } catch {}
      return parts.join(" ").toLowerCase()
    }

    function isRetryable(error) {
      const text = errorText(error)
      const type = String(error && typeof error === "object" && error.type ? error.type : "").toLowerCase()
      const status = Number(error && typeof error === "object" ? error.status ?? 0 : 0)
      if (/invalid[-_ ]?(request|argument)|context.{0,16}(overflow|length|window)|abort(ed)?|cancelled|content.{0,12}(policy|filter)/i.test(type)) {
        return false
      }
      if (status && retryStatuses.has(status)) return true
      if (extraPatterns.some((pattern) => pattern.test(text))) return true
      if (type.startsWith("provider.")) return true
      if (status >= 500 || status === 429 || status === 401 || status === 402 || status === 403 || status === 408 || status === 409) return true
      if (/wrong model|unknown model|model not found|invalid request|context length|context window|content policy|content filter/i.test(text)) {
        return false
      }
      // The retry hook is only invoked for provider-side failures that the host
      // is considering retrying, so other provider errors are retryable here.
      return text.length > 0
    }

    async function sessionAgentName(event, session) {
      return (
        (session && (session.agent || session.agentID || session.agentId)) ||
        (event && (event.agent || event.agentID)) ||
        "build"
      )
    }

    async function agentModel(agentName) {
      try {
        const result = await ctx.agent.get({ agentID: String(agentName), location: { directory } })
        const agent = result && result.data ? result.data : result
        return parseModel(agent && agent.model)
      } catch {
        return undefined
      }
    }

    await ctx.session.hook("retry", async (event) => {
      if (!event || handledEvents.has(event)) return
      if (event.decision && event.decision.retry === true && event.decision.delay === 0) return
      handledEvents.add(event)
      const failed = parseModel(event.model)
      if (!failed) return
      if (!isRetryable(event.error)) {
        log("retry-not-retryable", { sessionID: event.sessionID, agent: event.agent, model: formatModel(failed), error: errorText(event.error).slice(0, 200) })
        return
      }
      markFailed(failed)
      const state = readState()
      const agentName = String(event.agent || "build")
      const inventory = await inventoryMap()
      const choice = chooseNext(agentName, failed, inventory, state)
      if (!choice.model) {
        log("retry-no-fallback", {
          sessionID: event.sessionID,
          agent: agentName,
          model: formatModel(failed),
          skippedPaid: choice.skippedPaid,
          skippedCooling: choice.skippedCooling,
        })
        event.decision = { retry: false }
        return
      }
      try {
        await ctx.session.switchModel({ sessionID: event.sessionID, model: choice.model })
        const latest = readState()
        if (!latest.sessions[event.sessionID]) {
          latest.sessions[event.sessionID] = {
            original: formatModel(failed),
            agent: agentName,
            createdAt: Date.now(),
          }
        }
        latest.sessions[event.sessionID].updatedAt = Date.now()
        writeState(latest)
        event.decision = { retry: true, delay: 0 }
        log("retry-fallback", {
          sessionID: event.sessionID,
          agent: agentName,
          from: formatModel(failed),
          to: formatModel(choice.model),
          attempt: event.attempt,
          error: errorText(event.error).slice(0, 200),
          skippedPaid: choice.skippedPaid,
          skippedCooling: choice.skippedCooling,
        })
      } catch (error) {
        log("retry-switch-failed", { sessionID: event.sessionID, agent: agentName, from: formatModel(failed), to: formatModel(choice.model), error: String(error) })
      }
    })

    await ctx.session.hook("prompt", async (event) => {
      if (!event || !event.sessionID) return
      if (promptLocks.has(event.sessionID)) return
      promptLocks.add(event.sessionID)
      try {
        let session
        try {
          const result = await ctx.session.get({ sessionID: event.sessionID })
          session = result && result.data ? result.data : result
        } catch {}
        let agentName = await sessionAgentName(event, session)
        let current = parseModel(session && session.model)
        if (!current) current = await agentModel(agentName)
        if (!current) current = agentDefaults(agentName)

        const state = readState()
        let stateChanged = pruneState(state)
        const stored = state.sessions[event.sessionID]

        if (stored && stored.original) {
          const original = parseModel(stored.original)
          if (original && !isCoolingDown(state, original)) {
            if (!current || !sameModel(current, original)) {
              try {
                await ctx.session.switchModel({ sessionID: event.sessionID, model: original })
                log("recovered-original", { sessionID: event.sessionID, agent: agentName, from: current ? formatModel(current) : undefined, to: formatModel(original) })
              } catch (error) {
                log("recover-switch-failed", { sessionID: event.sessionID, agent: agentName, to: formatModel(original), error: String(error) })
              }
            }
            delete state.sessions[event.sessionID]
            stateChanged = true
            if (stateChanged) writeState(state)
            return
          }
        }

        if (current && isCoolingDown(state, current)) {
          const inventory = await inventoryMap()
          const choice = chooseNext(agentName, current, inventory, state)
          if (choice.model) {
            try {
              await ctx.session.switchModel({ sessionID: event.sessionID, model: choice.model })
              if (!state.sessions[event.sessionID]) {
                state.sessions[event.sessionID] = {
                  original: formatModel(current),
                  agent: agentName,
                  createdAt: Date.now(),
                }
              }
              state.sessions[event.sessionID].updatedAt = Date.now()
              writeState(state)
              log("prompt-preflight-fallback", {
                sessionID: event.sessionID,
                agent: agentName,
                from: formatModel(current),
                to: formatModel(choice.model),
                skippedPaid: choice.skippedPaid,
                skippedCooling: choice.skippedCooling,
              })
            } catch (error) {
              log("preflight-switch-failed", { sessionID: event.sessionID, agent: agentName, from: formatModel(current), to: formatModel(choice.model), error: String(error) })
            }
          } else {
            log("prompt-no-fallback", {
              sessionID: event.sessionID,
              agent: agentName,
              model: formatModel(current),
              skippedPaid: choice.skippedPaid,
              skippedCooling: choice.skippedCooling,
            })
          }
        } else if (stateChanged) {
          writeState(state)
        }
      } finally {
        promptLocks.delete(event.sessionID)
      }
    })

    log("initialized", {
      directory,
      cooldownSeconds: cooldownMs / 1000,
      globalModels: chainForAgent("build").map(formatModel),
      agents: Object.keys(config.agents || {}),
      allowPaidFallbacks: config.allow_paid_fallbacks === true,
    })
  },
})

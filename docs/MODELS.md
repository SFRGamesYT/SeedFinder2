# SeedFinder2 — model fallback configuration

Scope: OpenCode v2.5.1, project `C:\Users\SFRGa\Documents\Codex\2026-12-14\new-chat-2\SeedFinder2`.

## Files

- `.opencode/agents/*.md` — role definitions. OpenAI models were removed from every role because the live provider returns "ChatGPT usage limit reached" until the user reset (~02:40). All current role primaries are free/included models.
- `.opencode/opencode-fallback.json` — plugin configuration: global fallback chain, per-agent chains, retryable error patterns, cooldown, and the free-model guard.
- `.opencode/plugins/seedfinder-fallback/index.ts` — project-local V2 plugin (`seedfinder-fallback`). Implements:
  - a `session.hook("retry")` handler that marks the failed model unavailable, switches the affected session to the next usable free model, and sets the retry decision to retry immediately (same-step retry, so the run keeps exit 0 and the session is not restarted);
  - a `session.hook("prompt")` handler that skips a primary model that is still in cooldown for a new prompt, and restores the original model once its cooldown has expired (reuse on recovery).
  - cooldown/state is stored in `.opencode/fallback/state.json` (git-ignored) so it is shared across plugin instances and survives reloads.
- `.opencode/fallback/events.log` and `state.json` — runtime ledger and event log (git-ignored).

## Investigated npm plugins

| Plugin | Version | Audit result |
| --- | --- | --- |
| `opencode-runtime-fallback` | 0.3.1 | Full featured (per-agent chains, cooldowns, subagent/foreground fallback, compaction fallback). On OpenCode 2.5.1, a top-level failed primary still makes the CLI run exit 1 and log "Failed to drain Session" even though the fallback continuation output appears. Not used as the final solution. |
| `opencode-fallback-model` | 0.1.0 | Clean same-step native retry (exit 0), but it has no cooldown/recovery, no per-agent chains, no free-only guard, and it leaves the session on the fallback model forever. Used only as a diagnostic reference. |
| local `seedfinder-fallback` | 0.1.0 (project) | Chosen. Combines the clean immediate retry of `opencode-fallback-model` with cooldown, per-agent chains, same-session original-model recovery, and a hard free-model allowlist. |

No paid API model is ever chosen: `allow_paid_fallbacks` is `false`, and candidate filtering rejects anything that is not an OpenCode free model (e.g. `*-free`, `big-pickle`), an OpenRouter `:free` model, or a Gemini free-tier model. The OpenAI models are absent from every configured chain.

## Config notes

- `cooldown_seconds: 900` — a failed model is skipped for 15 minutes in the shared ledger; expiry restores it automatically (reuse on recovery).
- `retryable_error_patterns` includes: usage-limit reached, provider returned error, model unavailable, high demand, ECONNRESET, socket/connection reset, fetch failed, timeout, upstream request failed, internal server error, bad gateway, gateway timeout, rate limit, quota, overloaded, temporarily unavailable, try again.
- `retry_on_errors` includes HTTP/usage status codes: 401, 402, 403, 408, 409, 425, 429, 500, 500-series retries, 504, 529.
- Non-retryable classes (invalid request, context overflow, abort/cancel, content policy) are not switched.

## Verified model smoke tests (2026-12-15)

Returned OK in isolated smoke tests at the time: `opencode/deepseek-v4.1-flash-free`, `opencode/mimo-v2.6-flash-free`, `opencode/flint-v1.1-free`, `opencode/nemotron-3.5-lightning-free`, `opencode/nemotron-3.5-super-vl-free`, `opencode/hy4-flash-free`, `opencode/iceman-free`, `opencode/subq-savant-1.4-free`, `opencode/big-pickle`, `google/gemini-3.8-flash`, `google/gemini-flash-latest`.

OpenRouter `:free` models (`z-ai/glm-5.3`, `google/gemma-4-26b`, `google/gemma-4-31b`, `nvidia/nemotron-3-ultra`, `nvidia/nemotron-3.5-lightning`, `meta/muse-ember`) returned OK in isolated probes but later hit the OpenRouter free daily limit during the session, so none are in the final chains.

Not usable / failing at the time: every `openai/*` (ChatGPT usage limit), `google/gemini-3.1-pro-preview` and `google/gemini-pro-latest` (free tier limit 0 tokens/min), `google/gemini-3.6-flash` (high demand), `opencode/tidepool-alpha-free` ("Model is unavailable").

## Current role models

| Agent | Primary model |
| --- | --- |
| build (default) | `opencode/deepseek-v4.1-flash-free` (from agent config / user default) |
| lead-engineer | `google/gemini-3.8-flash` |
| vanilla-researcher | `google/gemini-3.8-flash` |
| native-algorithm-engineer | `opencode/deepseek-v4.1-flash-free` |
| cuda-engineer | `opencode/deepseek-v4.1-flash-free` |
| overworld-specialist | `google/gemini-3.8-flash` |
| nether-specialist | `opencode/nemotron-3.5-lightning-free` |
| route-specialist | `opencode/mimo-v2.6-flash-free` |
| independent-correctness-auditor | `google/gemini-3.8-flash` |
| test-engineer | `opencode/flint-v1.1-free` |
| performance-analyst | `opencode/flint-v1.1-free` |
| documentation-assistant | `opencode/nemotron-3.5-lightning-free` |

Per-agent fallback chains are defined in `.opencode/opencode-fallback.json` under `agents`; the global chain applies to the default/build agent and to any agent without its own chain. Chains prefer alternating between OpenCode (included) and Google Gemini (free tier).

## Behaviour tests performed

Evidence log: `build/fallback-test-evidence/plugin-logs/events.log` (snapshot of `.opencode/fallback/events.log`).

- **T1 retry fallback (immediate, same session):** `-m openai/gpt-6.3-astra-fast`, prompt "Reply with exactly: FALLBACK_OK". Log: `retry-fallback`, `from: openai/gpt-6.3-astra-fast` → `to: opencode/deepseek-v4.1-flash-free`. Exit 0, answer `FALLBACK_OK`.
- **T2 preflight skip of cooled model:** new session with the cooled OpenAI model. Log: `prompt-preflight-fallback`, from `openai/gpt-6.3-astra-fast` to a free model; no OpenAI request was made.
- **T3 cooldown reuse:** after the OpenAI cooldown expired, the same model was requested again; it failed again and the chain advanced to the next free model; answer still returned (exit 0).
- **T4 per-agent chain:** with `lead-engineer` and a cooled-down `opencode/deepseek-v4.1-flash-free`, the lead-engineer chain was used (cooled model skipped, next chain entry chosen). Per-agent config from `.opencode/opencode-fallback.json` was respected.
- **T5 foreground subagent:** temporary parent agent launched `fb-test-child` whose primary was the failing OpenAI model. Child session log: `retry-fallback`, from `openai/gpt-6.3-astra-fast` to a free model; parent received `CHILD_FALLBACK_OK`; exit 0.
- **T6 free-only guard:** temporary agent chain contained `openai/gpt-6.1-sol` before a free model. Log: `skippedPaid: ["openai/gpt-6.1-sol"]`, fallback selected the free model; no OpenAI model was used as a fallback.
- **T7 same-session recovery:** after the original model's cooldown expired, continuing the same session logged `recovered-original` back to the original model; the request failed again as expected and the chain advanced again; exit 0.
- **T8 parallel independent runs:** one run with the quota-limited OpenAI model and one run on a healthy model ran concurrently. Both exited 0; the failing run recovered through one or more fallbacks, the healthy run was unaffected. This also exercised multi-hop fallback when transient overloads hit consecutive models.

## Limitations (observed)

- `experimental.model.resolve` only allows swapping within the same provider, so cross-provider preflight switching is done via the `prompt` admission hook and via the `retry` fallback path.
- Preflight skipping was observed for top-level CLI sessions. For subagents, the retry-hook fallback was verified; preflight skipping of an already-cooled subagent primary is not separately verified.
- The OpenAI models remain unconfigured in chains. Re-test them after the ChatGPT reset if they should be re-enabled as primaries/fallbacks.
- Runtime state (`.opencode/fallback/state.json`) is intentionally git-ignored; the evidence copy lives under `build/fallback-test-evidence/plugin-logs/`.

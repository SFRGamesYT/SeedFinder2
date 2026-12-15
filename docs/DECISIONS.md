# SeedFinder2 — decisions and evidence

## 2026-12-15 — OpenCode takeover bootstrap

- **Do not rewrite or restart the project.** Existing code, baseline runs and fixtures are kept. `build/` and `runs/` stay untracked.
- **OpenAI models are temporarily disabled** in agent assignments because the live provider returns "ChatGPT usage limit reached" (user: resets ~02:40). Fallback is to verified Gemini and OpenCode-free models; re-test OpenAI after reset rather than assuming availability.
- **No paid OpenRouter models are configured.** Only `:free` OpenRouter endpoints were attempted; `z-ai/glm-5.3:free` was failing, others pending. OpenCode-free models worked.
- **Read-only auditor is enforced by permissions**, not just prompt text: `edit` and `shell` are denied.
- **PowerShell 7 is absent.** Commands tested with `powershell.exe` (5.1). Do not claim `pwsh` was used.
- **Spawn/treasure bottleneck interpretation:** the current native `windowCell` checks treasure distance to the full 176×176 possible-spawn box (`Δ ∈ [-80, 95]` from the origin chunk), which is conservative in the sense of not rejecting valid seeds but over-approximates the real spawn. Empirical 55/55 spawns lie in the origin chunk. Any tightening must be proven/conservative from the 26.3 spawn algorithm; empirical proximity alone is not enough for a hard rejection.
- **Parallel verification candidate:** measured ~1.52× speedup over 55 world opens with 4 concurrent worlds. Treat as un-integrated until determinism and checkpoint semantics are tested.
- **Model fallback solution (2026-12-15):** use the project-local `seedfinder-fallback` plugin with `.opencode/opencode-fallback.json`. It was chosen after source-auditing `opencode-runtime-fallback` (0.3.1) and `opencode-fallback-model` (0.1.0). `opencode-runtime-fallback` was removed from the global plugin config: on OpenCode 2.5.1 it made top-level runs exit 1 after printing the fallback result. The chosen plugin combines `opencode-fallback-model`'s immediate same-step retry with file-backed cooldowns, per-agent chains, original-model recovery on the next prompt in the same session, and a hard free-model allowlist (`allow_paid_fallbacks: false`).

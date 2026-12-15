# SeedFinder2 — decisions and evidence

## 2026-12-15 independent review

- **Preliminary surface remains diagnostic.** The installed 26.3 Overworld density
  functions supply the spline data at build time. The CUDA tests compare raw float
  bits against independent game samplers. A positive coarse density says nothing
  conclusive about collision faces or water at the final surface. Keep the full
  121-chunk envelope and use generated terrain for production spawn.
- **Zero placement attempts are conclusive under the existing survey rules.**
  The same signed seed, actual spawn, horizontal radius, chunk position and
  vanilla frequency check feed both paths. Moving this pure computation forward
  does not change the order of chunk requests for worlds with an attempt. Only
  range mode skips the later checks when the set is empty. A placement alone
  cannot establish that a real chest generated.
- **One verification pool per run.** Recreating the executor every batch lost
  the per-thread cache and left 49 preload directories in the baseline GPU job.
  Bound the number of tasks in flight by both worker count and remaining candidate
  slots. Pending work drains in input order before the next Nether gate. Join
  workers before releasing each job's resource manager and storage lock.
- **Regression policy stays strict.** Same-world selector comparisons distinguish
  selector errors from variation across separately generated worlds. A change
  in a historical spawn still fails the existing 27-row comparison.

## 2026-12-15 — OpenCode takeover bootstrap

- **Do not rewrite or restart the project.** Existing code, baseline runs and fixtures are kept. `build/` and `runs/` stay untracked.
- **OpenAI models are temporarily disabled** in agent assignments because the live provider returns "ChatGPT usage limit reached" (user: resets ~02:40). Fallback is to verified Gemini and OpenCode-free models; re-test OpenAI after reset rather than assuming availability.
- **No paid OpenRouter models are configured.** Only `:free` OpenRouter endpoints were attempted; `z-ai/glm-5.3:free` was failing, others pending. OpenCode-free models worked.
- **Read-only auditor is enforced by permissions**, not just prompt text: `edit` and `shell` are denied.
- **PowerShell 7 is absent.** Commands tested with `powershell.exe` (5.1). Do not claim `pwsh` was used.
- **Spawn/treasure bottleneck interpretation:** the current native `windowCell` checks treasure distance to the full 176×176 possible-spawn box (`Δ ∈ [-80, 95]` from the origin chunk), which is conservative in the sense of not rejecting valid seeds but over-approximates the real spawn. Empirical 55/55 spawns lie in the origin chunk. Any tightening must be proven/conservative from the 26.3 spawn algorithm; empirical proximity alone is not enough for a hard rejection.
- **Parallel verification candidate:** measured ~1.52× speedup over 55 world opens with 4 concurrent worlds. Treat as un-integrated until determinism and checkpoint semantics are tested.
- **Model fallback solution (2026-12-15):** use the project-local `seedfinder-fallback` plugin with `.opencode/opencode-fallback.json`. It was chosen after source-auditing `opencode-runtime-fallback` (0.3.1) and `opencode-fallback-model` (0.1.0). `opencode-runtime-fallback` was removed from the global plugin config: on OpenCode 2.5.1 it made top-level runs exit 1 after printing the fallback result. The chosen plugin combines `opencode-fallback-model`'s immediate same-step retry with file-backed cooldowns, per-agent chains, original-model recovery on the next prompt in the same session, and a hard free-model allowlist (`allow_paid_fallbacks: false`).

## 2026-12-15 (cont.) — cached world resources, parallel verification, PowerShell 5.1 fixes

- **Cached world resources are per thread, not global.** Datapack/registries/initial world data are loaded once per thread (ThreadLocal `Factory` in `java/World.java`); each world then pays only its own seed, level data and spawn search. Opt out with `-DsharedResources=false`.
- **Per-seed dimension registries must be re-bound into the shared `LayeredRegistryAccess`.** When reusing a template stem's registries for new seeds, replace the `RegistryLayer.WORLD` layer with the per-seed `WorldDataAndGenSettings.finalDimensions()` (`LayeredRegistryAccess.replaceFrom(RegistryLayer.WORLD, worldLayer, out.finalDimensions())`). Without this, `createLevels()` keeps the template's seed-0 generators and worldgen (spawn/loot) is wrong (e.g. seed `-568888923` spawn Y 64 instead of 69).
- **Parallel world verification defaults to 4** (`verifyParallel=4` in `profiles/defaults.properties`, `-VerifyParallel n` on `Search.ps1`, range 1..8). Tasks are committed in seed order; stop/limit drains already-submitted tasks before pausing.
- **The spawn/status nondeterminism is pre-existing** (present between two canonical runs). Exact historical spawn/status comparisons are therefore not reproducible for every seed; `Regression.ps1` keeps its strict comparison (it still fails on `-568888923` spawn Y). Relaxing it is a separate, explicit decision.
- **PowerShell 5.1 compatibility fixes** (Search.ps1 SHA-256, Test.ps1 Out-File ascii, Regression.ps1 ConvertFrom-Json without -Depth) are required because only Windows PowerShell 5.1 is installed.

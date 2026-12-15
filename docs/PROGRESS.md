# SeedFinder2 — verified progress

Updated 2026-12-15 (OpenCode takeover session). Only facts actually inspected or executed in this checkout are recorded here; historical baseline numbers are labelled as such.

## Checkout and toolchain (verified this session)

- Root: `C:\Users\SFRGa\Documents\Codex\2026-12-14\new-chat-2\SeedFinder2`.
- Git: branch `main`, single commit `8d293f7` ("Initial commit: SeedFinder2 for Minecraft Java 26.3"), remote `origin` = `https://github.com/SFRGamesYT/SeedFinder2.git`. Nothing was pushed or published.
- Untracked: `context/` (handoff prompt and historical CSVs/ZIP; keep out of commits unless approved). `build/`, `runs/`, `logs/` are git-ignored.
- `SeedFinder2-55.csv` was not found on disk; the 55 historical IDs exist in `fixtures/seeds.txt` and match the list in `AGENTS.md`. The 27 historical CSV observations exist in `fixtures/Latest-21.csv` and `fixtures/Earlier-6.csv` (also under `context/`).
- Toolchain verified: Microsoft JDK `25.0.4.1`, CUDA `13.4` (`V13.4.59`), VS 2022 Build Tools, Loom cache at `~/.gradle/caches/fabric-loom/26.3`.
- PowerShell: **only Windows PowerShell 5.1** is installed (`pwsh` is not on PATH or in the usual install directories). `Build.ps1` ran successfully through `powershell.exe -NoProfile -ExecutionPolicy Bypass -File Build.ps1`. Scripts should be documented/tested for 5.1 compatibility or PowerShell 7 must be installed by the user.
- `Build.ps1` (full CPU+CUDA+Java) completed without error this session; `check.exe`, `cpu.exe`, `gpu.exe` and `build/classes` were produced.

## Baseline artifacts found in the checkout (historical, not re-run this session)

- `runs/baseline-55/`: 55-seed verified run, `Findings.md`, `historical-comparison.csv` (27 rows matched), `worlds.jsonl` (55 worlds), `seeds.txt` (6 restricted-scope candidates: `-572469624`, `308840255`, `-563462311`, `-568888923`, `-596418908`, `-548859918`).
- `runs/benchmark50k/`: `[-600000000, -599950000)` in 4096-seed batches took **225.86 s** (~221 seeds/s). Stage timings: origin 18.4 s, native placement+iron 1.03 s, biome 2.96 s, Nether gate 18.3 s, world verification 174.6 s for 136 worlds (125 failed treasure within actual spawn limit, 1 short of iron, 10 no confirmed entry). `status.txt` reports 221.99 seeds/s.
- `runs/check256`, `runs/cuda256` also present.

## Measurements made this session

### World spawn vs noise origin (55 fixture seeds, real `World.open`)

- Real spawn was inside the origin chunk block range on **55/55** seeds: `Δx = 0`, `Δz = 0..5` relative to `originChunk*16`.
- Serial 55 worlds (including one template world + origin computation): **36.05 s**.
- 4 concurrent worlds: **23.75 s** (~1.52×), identical spawn/delta rows; per-world wall time rose from 0.655 s to 1.718 s due to contention.
- Implication: the gate's 176×176 spawn box is a conservative over-approximation that admits treasure close to the box edge while actual spawn is usually in the origin chunk; that explains the reported 125/136 false positives. A sound tightening still needs a safe origin-chunk-validity/spawn prediction (not yet implemented).

### OpenCode model catalogue and auth (no secrets recorded)

- Installed OpenCode desktop v2.5.1 (`opencode-cli.exe` under `%LOCALAPPDATA%\Programs\ai.opencode.desktop\resources`). Global config directory has only `service.json`; no prior project `.opencode/` or `opencode.jsonc`.
- Stored provider auth entries exist for Gemini, OpenAI, OpenCode and OpenRouter.
- `opencode models` lists 383 models (openrouter 335, openai 18, google 18, opencode 11).
- OpenAI models fail with "ChatGPT usage limit reached"; user says the limit resets around 02:40. Do not assign OpenAI until re-tested after reset.
- Verified working with a one-line `opencode run` smoke test: `google/gemini-3.8-flash`, `opencode/mimo-v2.6-flash-free`, `opencode/flint-v1.1-free`, `opencode/nemotron-3.5-lightning-free`, `opencode/big-pickle`.
- `openrouter/z-ai/glm-5.3:free` returned repeated provider errors. `google/gemini-4-neon` did not return promptly in the first probe.

Pre-existing vanilla nondeterminism (present in canonical runs too; not introduced by these changes):

- Canonical run `build/probe9/canon.jsonl` vs a second canonical run `build/probe11/canon2.jsonl` differ for: `-532534652` validStarts 404 vs 416; `-596418908` status `geometry pending route evaluation` vs `no confirmed entry layout`; `-568888923` spawn Y 69 vs 64; `437560245` spawn Y 63 vs 71.
- The same fields flip in the serial (`runs/vpar1/verified.csv`) vs parallel=4 (`runs/vpar4b/verified.csv`) comparison for the same seeds.
- Consequence: exact spawn/status comparisons against historical truth are not reproducible for every seed; the 27 historical spawns matched exactly in the serial list run.

### Cached world resources, parallel verification and PowerShell 5.1 fixes (this session)

PowerShell 5.1 compatibility (only `powershell.exe` exists; `pwsh` is absent):

- `Search.ps1`: `[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData(...))` replaced with `SHA256.Create()` + `ComputeHash` + manual `ToString('X2')` hex join (both are .NET 6+ APIs absent in PowerShell 5.1). Fingerprint format unchanged.
- `Test.ps1`: native stdout redirection with `>` writes UTF-16LE under PowerShell 5.1, which Java's UTF-8 reader rejects (`MalformedInputException`). Redirects now use `| Out-File ... -Encoding ascii`.
- `Regression.ps1`: removed `ConvertFrom-Json -Depth 64` (the parameter does not exist in PowerShell 5.1).

New option `verifyParallel` (1..8, default 4; `-VerifyParallel n` on `Search.ps1`): world verification inside a batch is submitted to a fixed thread pool of `par` workers; completed observations are committed in seed order (ArrayDeque head-first), so journal/checkpoint order is preserved. On stop/limit the already-submitted tasks are drained and committed before pausing. `-DsharedResources=false` restores the canonical per-world path.

Cached world resources (`java/World.java`): datapack/registries/initial world data are loaded once per thread (ThreadLocal `Factory`) instead of once per world. Each world then only pays its own seed, level data and spawn search. Critical detail: the per-seed dimension registries must be re-bound into the shared `LayeredRegistryAccess` (replace the `RegistryLayer.WORLD` layer with the per-seed `WorldDataAndGenSettings.finalDimensions()`); otherwise `createLevels()` keeps the template's seed-0 generators and the world is generated with the wrong seed's RNG (spawn/loot wrong, e.g. seed `-568888923` spawn Y 64 instead of 69).

Validation vs canonical (55 fixture seeds, `build/probe13/shared3.jsonl` vs `build/probe9/canon.jsonl`): spawn X/Z, to16, treasure/loot and status agree on all seeds except pre-existing vanilla nondeterminism (see below). All 27 historical spawns matched exactly in the serial list run (`runs/vpar1/verified.csv`).

Measurements (50k range `[-600000000,-599950000)`, batch 4096):

| Run | Total | Seeds/s | Verify stage | Notes |
| --- | ---: | ---: | ---: | --- |
| baseline (`perfbase`, serial verify) | 144.5 s | 330.5 | 117.3 s (136 worlds) | pre-change |
| shared + parallel verify=4 (`perfpar`) | 124.4 s | 376.5 | 88.4 s | 1.16x end-to-end, 1.33x on verify |
| shared + parallel verify=2 (`perfpar2`) | 129.0 s | 364.3 | 93.5 s | 1.12x end-to-end |

On the 55-seed list: verify stage 152.9 s (serial) -> 87.9 s (parallel=4) = 1.74x.

## Created

- `.opencode/agents/` with 11 role files (lead, vanilla researcher, native algorithm, CUDA, overworld, nether, route, independent auditor, test, performance, documentation). Permissions restrict each role's write paths; the auditor is read-only and has no shell.
- Model reassignment: all OpenAI role primaries were replaced with verified free/included models (Gemini free tier and OpenCode-free models). OpenAI models are deliberately absent from all fallback chains until the ChatGPT reset (~02:40).
- Model fallback: investigated `opencode-runtime-fallback` 0.3.1 and `opencode-fallback-model` 0.1.0 from the npm registry and their source; selected a project-local V2 plugin at `.opencode/plugins/seedfinder-fallback/index.ts` with config in `.opencode/opencode-fallback.json`. `opencode-runtime-fallback` was removed from the global plugin config after testing; it left top-level runs exiting 1 on OpenCode 2.5.1. `opencode-fallback-model` had no cooldown/recovery/per-agent chains/free-only guard. Full details in `docs/MODELS.md`.
- Docs: `docs/PROGRESS.md`, `docs/BENCHMARKS.md`, `docs/DECISIONS.md`, `docs/MODELS.md`.

## Next actions

1. `Test.ps1 -CpuOnly -Worlds` was re-run: engine trace/cap, Gate (55 fixtures, 6 candidates) and Survey (55 worlds) pass; the historical regression (`Regression.ps1`) still fails on seed `-568888923` because the recorded spawn Y (69) is not reproducible in fresh canonical runs (some runs give Y 64; see pre-existing nondeterminism above). Decide whether to relax the spawn comparison or keep it strict.
2. Re-run the 50k benchmark once more after any further change; current best: shared resources + parallel verify=4, 124.4 s / 376.5 seeds/s (baseline 144.5 s / 330.5 seeds/s).
3. Re-test OpenAI models after the ~02:40 reset if primary OpenAI roles should be restored.

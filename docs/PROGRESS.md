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

## Created

- `.opencode/agents/` with 11 role files (lead, vanilla researcher, native algorithm, CUDA, overworld, nether, route, independent auditor, test, performance, documentation). Permissions restrict each role's write paths; the auditor is read-only and has no shell.
- Model reassignment: all OpenAI role primaries were replaced with verified free/included models (Gemini free tier and OpenCode-free models). OpenAI models are deliberately absent from all fallback chains until the ChatGPT reset (~02:40).
- Model fallback: investigated `opencode-runtime-fallback` 0.3.1 and `opencode-fallback-model` 0.1.0 from the npm registry and their source; selected a project-local V2 plugin at `.opencode/plugins/seedfinder-fallback/index.ts` with config in `.opencode/opencode-fallback.json`. `opencode-runtime-fallback` was removed from the global plugin config after testing; it left top-level runs exiting 1 on OpenCode 2.5.1. `opencode-fallback-model` had no cooldown/recovery/per-agent chains/free-only guard. Full details in `docs/MODELS.md`.
- Docs: `docs/PROGRESS.md`, `docs/BENCHMARKS.md`, `docs/DECISIONS.md`, `docs/MODELS.md`.

## Next actions

1. Re-run `Test.ps1` (bounded, CPU+CUDA) to confirm the current verification pipeline after the rebuild.
2. Decide and implement the next safe improvement: either a sound early spawn check (research/derivation first) or bounded parallel world verification in the runner (measured 1.5× on 55 worlds, needs correctness and checkpoint tests).
3. Re-test OpenAI models after the ~02:40 reset if primary OpenAI roles should be restored.

# SeedFinder2 — verified progress

## Codex and OpenCode switching on 2026-12-15

- Installed the existing SeedFinder2 project instructions at the repository
  root. The words `handoff` and `resume` use the same prompt files as the
  OpenCode slash commands. The current task is at the top of [HANDOFF.md](../HANDOFF.md).
- The installed OpenCode 2.5.1 command registry listed both project commands
  on an isolated local server. No provider calls, paid model usage, fallback
  changes or quota monitoring were needed for this check.
- Tested `.\AgentState.ps1 handoff` and `.\AgentState.ps1 resume` from outside
  a disposable repository using Windows PowerShell 5.1 and PowerShell 7.
  Staged and unstaged edits, an untracked file with a space, repeated snapshots,
  same-status content changes, missing data and malformed JSON were covered.
  Staging and the working tree were preserved.
- This setup changed no scanner code. The existing GPU measurements and
  world checks below remain historical results. No new model session was
  asked to modify the project as part of the command tests.

## Independent review on 2026-12-15

Starting checkout was `main` at `fc59526`, ten commits ahead of the local
`origin/main` reference at `8d293f7`. The handoff's `e08ea92` differs by the
handoff document alone. Preserved the two pending edits to the seventh fixture
and the chest sentinel comment. The project instructions were available in the
user's Downloads folder. The original 55-row CSV was in the sibling outputs folder.

### Reproduced and extended

- Ran `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Test.ps1 -Worlds`
  before changes and after a fresh build. Both runs passed the unchanged strict
  27-row regression, 56 generated chests, 18 portal checks and 180,480 barter
  comparisons. Evidence under `build/tests/` is in
  `fc481023cd21442a808cd6e9ae8f2c14` and `f3d934b165c3417abb0fb92f66bfb6d1`.
- Both surveys matched all 55 original classifications including six candidates.
  Relative to the CSV the first differed in spawn Y for 1053620 (73 to 69).
  The second differed for 518233 (72 to 68). Neither changed X/Z or loot.
  These are independent surveys. A candidate still needs actual practice.
- The rebuilt CPU and RTX 4060 matched all seven synthetic rows, four window
  boundaries and 63 real-world spawn and potential-loot rows. CUDA matched
  the four registered density functions across 33,280 columns. See
  [SPAWN-CUDA.md](SPAWN-CUDA.md) for the exact boundary of that result.
- Reproduced the four-worker `-Limit 1` overrun on six candidates. The first
  journal used to commit four. The fixed run committed one, then resumed at
  index one and returned the same six ranked seeds with `-Limit 0`. A test
  replays fresh survey rows through the scheduler and on-disk journal.
- Range verification now checks placement attempts at true spawn before
  enumerating player starts or simulating barter. Each worker retains its base
  registries across batches. Successful runs close their preload directories.
  The three desktop launchers use Windows PowerShell 5.1. Count, menu quit and
  an isolated pause request were exercised from another directory.

### Replaying the spawn-height variation

With resource sharing disabled, repeated fresh worlds had different vegetation
over the same X/Z. In the first eight repeats of -568888923 the server spawned
above grass at Y64 once and above oak leaves at Y69 seven times. For 518233
the top spruce leaves were at Y67 or Y71. A second series with the included
probe saw Y69, Y73, Y74 and Y76 for 1053620. Coordinates X and Z remained
fixed for these probes. This identifies changes in the blocks supporting spawn.
The reason decoration varies across fresh generations is still unresolved.

After building, run the optional probe from the repository root. The last
argument is the number of repeats per seed, between 1 and 16.

```powershell
. .\Env.ps1
$probe=New-Item -ItemType Directory "$build\tests\$([guid]::NewGuid().ToString('N'))"
Push-Location $probe
try {
    Invoke-Checked javac @('-encoding','UTF-8','-d','.',"$root\tests\SpawnReplay.java")
    Invoke-Checked java @('-Xmx5G','-XX:ActiveProcessorCount=8','-DsharedResources=false','-cp',".;$env:CLASSPATH",'SpawnReplay','8')
} finally { Pop-Location }
```

### Next steps

1. Compare CUDA base 3D noise and sloped cheese with registered vanilla samplers.
   Keep the preliminary surface command diagnostic until full block flags are
   available. Neither the new surface nor the offline selector rejects any seed.
2. Continue checking variation in terrain decoration and spawn height across
   repeated fresh worlds. Keep the existing strict regression.
3. Use a new run name for this source revision. The [bounded measurements](BENCHMARKS.md)
   do not represent a resumed full-range search.

## Earlier OpenCode notes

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

### Variation observed between canonical runs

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

Validation vs canonical (55 fixture seeds, `build/probe13/shared3.jsonl` vs `build/probe9/canon.jsonl`): spawn X/Z, to16 and treasure/loot agreed. Status can vary between canonical runs (see above). All 27 historical spawns matched exactly in the serial list run (`runs/vpar1/verified.csv`).

Measurements (50k range `[-600000000,-599950000)`, batch 4096):

Four workers reached 376.5 and 438.7 seeds/s versus 330.5 baseline (see `BENCHMARKS.md`). `benchmark_reset` spent 76.3 s verifying 136 worlds: 125 lacked generated treasure in spawn radius, one lacked iron, and ten lacked a confirmed entry layout. Zero candidates.

On the 55-seed list: verify stage 152.9 s (serial) -> 87.9 s (parallel=4) = 1.74x.

## Created

- `.opencode/agents/` with 11 role files (lead, vanilla researcher, native algorithm, CUDA, overworld, nether, route, independent auditor, test, performance, documentation). Permissions restrict each role's write paths; the auditor is read-only and has no shell.
- Model reassignment: all OpenAI role primaries were replaced with verified free/included models (Gemini free tier and OpenCode-free models). OpenAI models are deliberately absent from all fallback chains until the ChatGPT reset (~02:40).
- Model fallback: investigated `opencode-runtime-fallback` 0.3.1 and `opencode-fallback-model` 0.1.0 from the npm registry and their source; selected a project-local V2 plugin at `.opencode/plugins/seedfinder-fallback/index.ts` with config in `.opencode/opencode-fallback.json`. `opencode-runtime-fallback` was removed from the global plugin config after testing; it left top-level runs exiting 1 on OpenCode 2.5.1. `opencode-fallback-model` had no cooldown/recovery/per-agent chains/free-only guard. Full details in `docs/MODELS.md`.
- Docs: `docs/PROGRESS.md`, `docs/BENCHMARKS.md`, `docs/DECISIONS.md`, `docs/MODELS.md`.

## Next actions

1. Keep strict historical comparisons. `Test.ps1 -CpuOnly -Worlds` passed on rerun (55 worlds, 6 candidates, 56 chests, 27 historical checks; `build/tests/867759d00b684d07bbbf314c6c464734`). Investigate the intermittent spawn Y mismatch on `-568888923`.
2. Derive a conservative spawn/treasure test from Java 26.3 before porting it to CUDA. Compare against vanilla in shadow mode before enabling any rejection.
3. Paid fallbacks disabled again in `eb563d5`. The original OpenAI role mapping and post-reset quota were not verified.

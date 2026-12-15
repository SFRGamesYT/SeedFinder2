# SeedFinder2 handoff

## Current task

Updated 2026-12-15. The latest published engineering commit is `8f55d5d`
on `main`. Check live Git status when resuming. The local agent-switching
setup adds shared instructions, two OpenCode commands, a Git snapshot helper
and documentation. Preserve this work if it is still uncommitted.

**Next engineering step** — implement Minecraft Java 26.3 base 3D noise and
sloped cheese on the RTX 4060. Start with the installed server's density
functions. Extend `native/terrain.cuh` and `tests/TerrainOracle.java` using the
existing noise and spline code. Compare CUDA values at density lattice points
with the game's registered samplers, including signed extremes, shared low
bits, negative coordinates and the saved fixtures. Run `.\Test.ps1` first to
establish the baseline and `.\Test.ps1 -Worlds` for the integrated check.

**Verified before switching** — the last full suite passed 33,280 preliminary
terrain columns, 63 real-world selector cases and all 55 historical
classifications. The 50,000-seed GPU run took 78.44 s. See
[progress](docs/PROGRESS.md), [benchmarks](docs/BENCHMARKS.md) and
[CUDA scope](docs/SPAWN-CUDA.md) for evidence and limitations.

**Open issues** — preliminary surface height cannot establish a safe spawn.
Do not narrow the 121-chunk window or remove unresolved vanilla checks.
Fresh vegetation can change spawn Y even with caching disabled. Preserve
strict regression checks. No search was started for the handoff setup.
Check for active jobs before rebuilding. No new commit or push is pending
as part of the switching commands.

## Historical notes from earlier sessions

The following snapshot predates `8f55d5d`. Its branch status, pending edits
and next steps describe that earlier checkout.

**Follow-up on 2026-12-15.** The independent checkout review, additional tests,
runner fixes and bounded GPU measurements are in [PROGRESS.md](docs/PROGRESS.md)
and [BENCHMARKS.md](docs/BENCHMARKS.md). See [SPAWN-CUDA.md](docs/SPAWN-CUDA.md)
for the new seed-derived preliminary surface stage. The snapshot below records
the earlier starting point.

Snapshot: 2026-12-15, branch `main`, HEAD `e08ea92`. Local commits are ahead of `origin/main`; **do not push**. This document distinguishes production behavior from prototype components and test evidence. User goal: a high-quality, eventually fully CUDA-native Minecraft Java 26.3 seed search **without Java verification during production searches**. Differential testing against vanilla during development is still essential. Prefer correctness over an unproved fast rejection; maximize measured seeds/s. Do not start a full 2.1-billion-seed scan, discard results, or touch `context/`.

## Repository and actual implementation

- `Search.ps1` launches `java/Run.java`. Range mode uses `java/Gate.java` for native prefiltering and Java for biome/terrain validation, `NetherGate` and final `World`/`Survey`/`Report` checks. List mode bypasses range prefilters and directly surveys worlds. A full CUDA-only search **does not exist**.
- Default native executable is `build/cpu.exe`. In range mode, `Search.ps1 -Gpu` selects `build/gpu.exe`; `Gate.gpuPrepare()` calls `seed-window <btMax>` with signed seeds. `native/origin.cuh` computes the noise-derived *origin chunk* on the GPU, and the `windowKernel` in `native/main.cpp` computes potential treasure placements/loot in the same process. `Gate.stage()` still checks biome/structure eligibility in Java; `NetherGate.possible()` and complete world verification remain Java. `Run` commits observations in seed order.
- The origin is **not** the player spawn. The treasure window retains every chunk that might lie within `btMax` blocks of a spawn anywhere in vanilla's 11×11 chunk spiral, including fallback. This is deliberately conservative. Do **not** tighten it based solely on observed fixture spawns.
- `native/spawn.hpp` exposes `gpu.exe spawn <radius>`, an **offline/prototype** GPU spawn selector and treasure scanner taking already generated block flags and origin/fallback inputs. It is compiled and GPU-executed but **not called by `Search.ps1`**. It does not generate terrain or find the origin from a seed by itself. Inputs are described in `docs/SPAWN-CUDA.md`. Its treasure output is potential placement/loot, not proof a buried chest generated.
- `native/core.hpp` implements shared CPU/CUDA legacy RNG, placement, Nether placement, barter and chest-loot primitives. `Native.ps1` builds `cpu.exe` and compiles `native/main.cpp` as CUDA (`gpu.exe`, sm_89, CUDA 13.4, `--fmad=false`). `native/origin.cuh` is included by the GPU build; the separate inaccurate `native/cuda_window.cu` prototype was deleted.
- `java/World.java` uses a per-thread cached resource factory by default (`-DsharedResources=false` is the canonical opt-out); the per-seed world dimension registries **must** be re-bound using `replaceFrom(RegistryLayer.WORLD, ..., out.finalDimensions())`. `verifyParallel=4` by default, configurable 1–8, commits in seed order.

## Completed work and evidence

1. Cached Java world resources and ordered parallel verification; PowerShell 5.1 script fixes (`a397900`). Serial shared-cache-only measurement was **slower**, so do not credit the cache in isolation for an unmeasured speedup.
2. Historical chest-loot tests: `Test-Treasure.ps1` checked 27 historical CSV chest observations on **both actual `cpu.exe` and actual `gpu.exe`**, with identical complete CPU/GPU RNG/loot output and matching recorded iron/gold/TNT. This establishes supplied-position loot parity, not physical chest generation.
3. CUDA spawn selector/treasure scanner (`72937cf`): synthetic terrain-to-spawn tests passed on actual CPU and GPU executables. Earlier committed tests contained six cases; **this handoff's working tree contains a seventh uncommitted case** for chunk (0,0). `Native.ps1` compiled both executables and `Test-Spawn.ps1` printed `PASS cpu 7 ...` and `PASS gpu 7 ...` in this session. The seventh case checks an output prefix, not complete chest contents. No source edit after those runs.
4. CUDA seed-to-origin and treasure-window integration (`e08ea92`): `Test.ps1` (without `-Worlds`) was actually run after integration and passed CUDA/CPU builds, 27 historical loot checks per backend, six synthetic spawn checks per backend, 564-seed × 320-trade oracle comparison (180,480 trade draws), 18 portal combinations, and the 55-seed gate. Evidence: `build/tests/eef5b4462b574383b8879f18ed79d365` and the preceding session transcript. An ignored `build/PrepBench.java` compared ordered Java+CPU and CUDA origin/window lines across 50,000 seeds with **zero differences**. That is hardware-executed GPU code (not a simulation), but finite differential evidence, not a proof of universal parity.
5. On one earlier run, `Test.ps1 -CpuOnly -Worlds` processed all 55 worlds, 6 candidates and reported `PASS historical 27 spawn, chest loot, pearls and trades using historical chest obsidian` (`build/tests/867759d00b684d07bbbf314c6c464734`). Other runs have failed strict regression on intermittent spawn Y; see below. The latest full `Test.ps1 -Worlds` **has not been run** after the CUDA origin integration.

### Performance (actual executed, not projected)

Hardware: Ryzen 7 5800X, RTX 4060 8 GB, 32 GB RAM; Windows, JDK 25, CUDA 13.4. Same bounded 50,000-seed range `[-600000000,-599950000)`, batch 4096:

| Run (CPU native, before integrated CUDA origin) | Runner rate | Sum `verifyMs` | Sum `batchMs` |
| --- | ---: | ---: | ---: |
| `runs/perfbase` serial verification | 330.49 seeds/s | 117.343 s | 144.519 s |
| `runs/perfshared1` shared resources, serial | 296.61 seeds/s | 121.612 s | 159.320 s |
| `runs/perfpar2` shared, 2 verifiers | 364.26 seeds/s | 93.549 s | 129.029 s |
| `runs/perfpar` shared, 4 verifiers | 376.47 seeds/s | 88.418 s | 124.424 s |
| `runs/benchmark_reset` repeat shared, 4 verifiers | 438.70 seeds/s | 76.286 s | 106.381 s |

Rates come from `status.txt`; summed stage timings are **not end-to-end wall time** and overlap/omit runner overhead. The two four-worker runs vary substantially; do not claim a stable 438.7-seeds/s guarantee. In `benchmark_reset`, 136 worlds were verified: 125 rejected for no generated treasure near actual spawn, one for iron and ten for entry layout.

**GPU stage benchmark only** (ignored `build/PrepBench.java`): over those 50,000 seeds, summed CPU origin+window prep was **15.578 s**, GPU seed-origin+window prep **2.352 s** (~6.62× for that stage), zero output mismatches. It includes process overhead but excludes biome, Nether, world checks and other pipeline time. **No complete end-to-end `Search.ps1 -Gpu` 50k throughput has been measured since `e08ea92`.**

## Architectural decisions / correctness caveats

- Production should eventually drop Java world verification, **not** development-time comparisons/tests. Hard filters must be proven or conservative for the pinned 26.3 implementation; empirical proximity or a heuristic loot value may create false negatives.
- Vanilla `MinecraftServer.setInitialSpawn` obtains the noise-derived origin, sets a fallback, then tries the first valid position in a 121-chunk spiral via `PlayerSpawnFinder.getSpawnPosInChunk`. This tests up to 256 X-major/Z-inner columns per chunk using generated block states, heightmaps, fluids and collision. The 55 measured spawn X/Z offsets lying in the origin chunk **do not establish** that all spawns do.
- Spawn Y, validStarts and sometimes candidate/status vary **between canonical Java runs** (examples in `docs/PROGRESS.md`: `-568888923` Y 69 vs 64, `-532534652` validStarts 404 vs 416). Strict `Regression.ps1` remains in place. Diagnose the variability rather than weakening historical checks without a deliberate decision.
- A zero loot-table RNG seed must not be treated like ordinary populated chest loot. The native conservative window retains this case; the standalone spawn scanner reports potential RNG/loot and is not a complete generated-chest check.
- Search profiling is version/config specific. Changes to source invalidate run fingerprints; use a fresh `-RunName`. Never treat a previously journaled run as covering a changed filter.
- OpenAI "restore" commit `9fd2a97` was reverted by `eb563d5` because it guessed `gpt-4o`, failed to update agent files and enabled paid fallbacks contrary to the prior free-only constraint. Actual post-reset access and original model mapping were **not** verified; no need to spend on agents for this CUDA work.

## Failed approaches / mistakes to avoid

- The `97b3044` CUDA window "skeleton" used guessed chest iron, wrong seed/coordinate packing and invalid indexing; **it was never integrated, compiled or validated as a kernel**, and was removed in `f674831`. A separate Python treasure script used guessed coordinates and invalid syntax, never passed validation and was removed. An apparent mismatch for `-548859918` was caused by invented treasure coordinates; the historical chest is at (-23,65,25), chunk (-2,1). There is no demonstrated RNG discrepancy from that experiment. The true placement threshold is ~1%, not 1.33%.
- A later duplicate `native/cuda_spawn.cu` draft fabricated terrain heights and treated packed seed bits as chunk coordinates; **it was deleted without integration**. Do not revive or claim it predicts real spawn.
- Attempts to invoke `cpu.exe window 0 5` failed because `window` takes exactly one positive radius argument; passing zero and an extra argument is not a valid probe.
- Do not equate `nvcc` compilation with GPU execution. Here `gpu.exe` was actually run for loot/spawn synthetic fixtures and origin/window comparisons. The synthetic terrain input does **not** demonstrate actual seed-to-spawn CUDA generation.

## Unfinished work / recommended next steps

1. **First, review the dirty working tree.** HEAD is `e08ea92`. Two pre-handoff modifications are uncommitted: one seventh test case in `Test-Spawn.ps1`, and an explanatory comment in `native/main.cpp` (`chestX = chunkX*16+9` cannot equal zero, so the sentinel is safe). `Native.ps1` and `Test-Spawn.ps1` (7 cases on actual GPU) ran successfully after these edits. `context/`, `cpu.txt` and `native/__pycache__/` are untracked; leave them untouched without checking ownership. This handoff changes **only** `HANDOFF.md`, and no implementation was modified in response to the handoff request.
2. Inspect pinned vanilla 26.3 bytecode/data for the terrain pipeline: noise-router and positional random seeding, density functions, biome source, aquifer/fluids, surface rules, heightmaps, structures and collision flags. Implement seed-derived terrain on CUDA and feed `spawn.hpp` directly; it currently requires external column data. Use actual GPU runs and independent vanilla checks on adversarial seeds before enabling a rejection. Never substitute CPU emulation for actual CUDA testing.
3. Once exact player spawn is available, compare CUDA spawn X/Y/Z and generated treasure validity/loot to independent vanilla worlds. Only then replace the conservative window or skip Java world generation. Keep an opt-in Java reference test harness **outside production**.
4. Port the remaining Java-only early biome/structure check (`Gate.stage`), Nether gate, and full Overworld/Nether route generation, loot, portals and ranking; no claims of CUDA-only search before all necessary stages are covered. Measure end-to-end GPU throughput on a bounded fresh run name against the same CPU range. Do not invent future speedup estimates.
5. For present bounded checks: `powershell.exe -NoProfile -ExecutionPolicy Bypass -File Native.ps1` builds native CPU and GPU; `... -File Test.ps1` runs actual CPU/GPU comparisons; `... -File Test.ps1 -Worlds` also runs expensive full 55-world regression; `... -File Test-Spawn.ps1` tests synthetic selector on both executables. Windows PowerShell **5.1**, not `pwsh`, was installed in this environment. Run from repository root. No long unattended scan.

Other project decisions and measurements: `docs/DECISIONS.md`, `docs/PROGRESS.md`, `docs/BENCHMARKS.md`, `docs/SPAWN-CUDA.md`. Runtime evidence under ignored `runs/` and `build/` may not be portable to another checkout. Preserve them; do not regenerate numbers in documentation unless measured again.

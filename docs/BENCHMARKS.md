# SeedFinder2 — benchmarks

Hardware: Ryzen 7 5800X (8 cores/16 threads), RTX 4060 8 GB, 32 GB RAM, Windows. CUDA 13.4, Microsoft JDK 25.0.4.1, VS 2022 Build Tools.

## Independent full GPU runs on 2026-12-15

Both measurements used the same installed Java 26.3 server, four verification
workers, eight active Java processors, 5 GiB heap, no trade cap and prebuilt
binaries. Wall time includes the Windows PowerShell 5.1 launch. To repeat, use a
fresh run name after building.

```powershell
.\Build.ps1
.\Search.ps1 -Profile full -Start -600000000 -Stop -599950000 -Batch 4096 -VerifyParallel 4 -Gpu -RunName gpu50k_repeat
```

| Metric | Before, gpu50k_review_153103 | After, gpu50k_after_154229 |
| --- | ---: | ---: |
| Wall seconds | 87.277 | 78.441 |
| Seeds per wall second | 572.89 | 637.42 |
| Runner status, seeds/s | 579.05 | 644.81 |
| GPU origin and window, summed seconds | 2.750 | 2.622 |
| Biome, summed seconds | 2.074 | 2.092 |
| Nether, summed seconds | 11.106 | 11.288 |
| Verification, summed seconds | 66.177 | 57.247 |
| Preload folders left in the job | 49 | 0 |

The 13 batches agreed with each other and the earlier CPU `benchmark_reset`
counts. Of 50,000 seeds, 44,941 passed placement, 40,497 passed iron, 2,819
passed biome and 136 passed the Nether gate. Comparing both GPU logs row by
row gave the same 136 ordered seed and status pairs. Of these, 125 lacked
generated treasure in range of actual spawn, one fell short on iron and ten
lacked an entry layout. There were zero candidates.

The second run reused workers and checked for placement attempts immediately
after true spawn. Its observed wall time was 10.1% lower. One pair cannot
isolate the effect of each change or establish a stable speedup. The CUDA
surface diagnostic was outside both timed searches. The GPU preparation stage
overlaps other work, so summed stage times do not measure wall time.

The separate `PrepBench` comparison of the rebuilt binaries checked every
ordered origin and window line on the same 50,000 seeds. There were zero
differences. Java origin plus CPU window took 12.970 s in summed preparation
time and CUDA took 2.358 s. This measurement excludes downstream checks.
The local log is `build/tests/36a76c2fd8fa46f8b8786e42914d30e3/prep.log`.

## Historical baseline (from `runs/benchmark50k`, 2026-12-14 handover; not re-run in this session)

| Item | Value |
| --- | --- |
| Range | `[-600000000, -599950000)` = 50,000 seeds |
| Batch | 4096 |
| Workers | 8 Java processors, 5 GiB heap, CPU native window |
| End-to-end | 225.86 s (~221 seeds/s, reported 221.99 seeds/s) |
| Origin stage | 18.386 s |
| Native placement + iron | ~1.0 s combined (44,941 -> 40,497 survivors) |
| Biome + terrain | 2.960 s (40,497 -> 2,819) |
| Nether gate | 18.337 s (2,819 -> 136) |
| World verification | 174.635 s for 136 worlds; 125 failed treasure near spawn, 1 short iron, 10 no entry |

Microbenchmarks (RTX 4060 / 8 CPU threads, median of 5 warm runs): see `runs/baseline-55/Findings.md` for the table.

## Session measurements (2026-12-15, actually executed)

### Parallel world-open probe (55 fixture seeds)

Command shape (PowerShell 5.1, `build/Probe.java` throwaway diagnostic in ignored `build/`):

```powershell
. .\Env.ps1
Push-Location build
javac -encoding UTF-8 -cp $env:CLASSPATH -d classes Probe.java
Pop-Location
# serial and 4-concurrent, 55 seeds from fixtures/seeds.txt, -Xmx5G -XX:ActiveProcessorCount=8
```

| Concurrency | Seeds | Total wall time | Per-world mean | Per-world max | Notes |
| ---: | ---: | ---: | ---: | ---: | --- |
| 1 | 55 | 36.05 s | 0.655 s | 1.515 s | includes template world + origin |
| 4 | 55 | 23.75 s | 1.718 s | 2.739 s | identical spawn/delta rows, ~1.52× |

Origin/spawn result: all 55 real spawns had `Δx = 0`, `Δz ∈ [0,5]` from `originChunk * 16`.

Caveat: this probe is inside one JVM using `World.open` directly; integrating bounded parallel verification into `Run` still requires ordering, checkpoint and determinism tests.


### Cached resources + parallel world verification (2026-12-15, actually executed)

Same 50k range `[-600000000,-599950000)`, batch 4096, CPU native exe. Baseline (`runs/perfbase`) serial verification; new runs use the per-thread cached world factory (`-DsharedResources=true`, default) plus `verifyParallel` (1..8, default 4, `-VerifyParallel n` on `Search.ps1`).

| Run | Sum of batch times | Seeds/s | Verify stage (136 worlds) | Throughput vs baseline |
| --- | ---: | ---: | ---: | ---: |
| baseline `runs/perfbase` | 144.5 s | 330.5 | 117.3 s | 1.00x |
| `runs/perfshared1` (shared + serial) | 159.3 s | 296.6 | 121.6 s | 0.90x |
| `runs/perfpar2` (shared + parallel=2) | 129.0 s | 364.3 | 93.5 s | 1.10x |
| `runs/perfpar` (shared + parallel=4) | 124.4 s | 376.5 | 88.4 s | 1.14x |
| `runs/benchmark_reset` (repeat parallel=4) | 106.4 s | 438.7 | 76.3 s | 1.33x |

Rates come from `status.txt`; `batchMs` in `timing.csv` excludes some runner overhead. At 438.7 seeds/s, 50,000 seeds took about 114 s by the runner clock. The two four-worker runs used the same search code. Their spread is run-to-run variation; the serial measurement does not establish a cache-only speedup.

55-seed list (verify stage only): serial 152.9 s -> parallel=4 87.9 s = 1.74x.

Caveats: world verification is I/O and chunk-generation bound, so gains are modest; the per-thread factory adds one ~1 s preload per verify worker (spread over the batch). Results are equal to the canonical path modulo pre-existing vanilla nondeterminism (spawn Y, validStarts, occasional status flips); see `docs/PROGRESS.md`.

### CUDA noise origin + treasure window (2026-12-15)

Preparation only, `[-600000000,-599950000)`, batch 4096, eight Java workers,
5 GiB heap. For each batch the local `build/PrepBench.java` probe called
`Gate.prepare` with cpu.exe and `Gate.gpuPrepare` with gpu.exe, comparing
the ordered origin and window lines. Zero differences across 50,000 seeds.
Summed `originNs + nativeNs`: **15.578 s CPU vs 2.352 s CUDA (6.62×)**,
including native process startup. This excludes downstream search stages.
`Test.ps1` passed, including the integrated 55-fixture origin/window comparison.

### OpenCode smoke tests

See `docs/MODELS.md`.

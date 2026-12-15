# SeedFinder2 — benchmarks

Hardware: Ryzen 7 5800X (8 cores/16 threads), RTX 4060 8 GB, 32 GB RAM, Windows. CUDA 13.4, Microsoft JDK 25.0.4.1, VS 2022 Build Tools.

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

### OpenCode smoke tests

See `docs/MODELS.md`.

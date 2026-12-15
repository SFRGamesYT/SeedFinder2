# SeedFinder2

A Windows seed scanner for vanilla **Minecraft Java 26.3**. Stage 1 is implemented and tested. Terrain, portal and route analysis are experimental. Each line of `seeds.txt` is a **candidate for manual practice**, with no claim of a playable or timed route.

## Switching between Codex and OpenCode

Open the same **SeedFinder2** folder in both apps. The folder contains
`AGENTS.md` and `.git`. Start a fresh session after installing these instructions.
Use one writer at a time. The chat commands are separate from the seed search launchers.

| When | Codex chat | OpenCode chat |
| --- | --- | --- |
| Before leaving the current agent | `handoff` | `/handoff` |
| When taking over in the other app | `resume` | `/resume` |

Wait for the handoff to finish. It updates [HANDOFF.md](HANDOFF.md) and the
relevant project notes, records Git state locally and stops. Resume compares
the live checkout, inspects pending changes and verifies the next task before
continuing. If your quota runs out mid-task, make sure the first agent has
stopped writing and go straight to resume. Mention any goal that only existed
in the old chat. Both agents can read uncommitted work in this folder.

The plain words also work through `AGENTS.md` in a new project session.
These commands leave model selection, billing, Git publishing and seed searches
under your control.

For a manual checkout check, run `.\AgentState.ps1 resume`. The matching
`.\AgentState.ps1 handoff` records Git metadata only. The chat agent writes
the narrative and performs the engineering checks. Snapshots stay under ignored
`build/agent-switch/` and can be absent on a fresh clone. The digest covers HEAD,
Git status, staged changes and modified or untracked regular files up to 16 MiB.
Always inspect the actual diff, especially for larger files and links.

## Start here

Double-click **Start-Resume.cmd**. Press Enter to recheck the saved 55 seeds. Option 4 is a bounded 256-seed smoke test. Options 2 and 3 are long searches. Choose the same option again to resume. **Pause.cmd** asks the worker to finish its current verification and commit the completed prefix. **Count-Seeds.cmd** shows the last selected run and waits for a key. No servers are started for players. There is no publication step.

Run these commands from the repo root in Windows PowerShell 5.1 or PowerShell 7.

```powershell
.\Build.ps1
.\Test.ps1
.\Test.ps1 -Worlds
.\Search.ps1 -Profile smoke
.\Search.ps1 -Profile recheck
.\Search.ps1 -Profile recheck -List .\fixtures\Latest-21.txt -RunName latest
.\Search.ps1 -Profile recheck -Gear 4 -RunName boots
.\Search.ps1 -Profile recheck -Strict -RunName strict
.\Search.ps1 -Profile smoke -Gpu -Batch 128 -RunName cuda-smoke
.\Search.ps1 -Profile full -Start -600000000 -Stop -599950000 -Batch 4096 -RunName sample50k
.\Search.ps1 -Profile full -Start -600000000 -Stop -599950000 -Batch 4096 -Gpu -RunName sample50k_gpu
.\Test.ps1 -Worlds -Benchmark
```

The basic suite compares four CUDA terrain functions against the pinned game. `-Worlds` also tests spawn selection on actual generated terrain, surveys the 55 fixtures, checks the match limit and replays the historical regression. `-Benchmark` adds native microbenchmarks and the fixed 50,000-seed **filter** benchmark. The two bounded search examples measure the full pipeline. Use a fresh run name after source changes.

To run the two long profiles explicitly, use one of these commands. Rerun exactly the same command to resume.

```powershell
.\Search.ps1 -Profile continuation
.\Search.ps1 -Profile full
```

The previous independent run covered [400000000, 500000000). The old main range was [-600000000, 1500000000), with 75,850,000 seeds processed before -524150000. Continuation starts there. Full deliberately repeats the entire range. No previous work is imported as verified progress. The upper bound is exclusive. Use signed decimal strings in lists, one seed per line, including for 9223372036854775807.

## Setup

- The launchers use the Windows PowerShell 5.1 executable shipped with Windows. Builds require JDK 25, VS 2022 Build Tools with C++ x64 and the Windows SDK. The GPU build targets CUDA 13.4 and an RTX 4060 (sm_89). Build with `.\Build.ps1 -CpuOnly` and test with `.\Test.ps1 -CpuOnly` to omit CUDA.
- The scripts find Microsoft JDK 25 in `$HOME\.jdks\ms-25*`, the VS installation via vswhere, the SDK under Windows Kits 10 and nvcc on PATH. Set SF_JDK and SF_LOOM to override the JDK and the Loom version directory. Use the same PowerShell version for the tests and the launchers.
- Supply an existing vanilla Fabric Loom cache under `$HOME\.gradle\caches\fabric-loom\26.3`. Both `minecraft-server.jar` and `minecraft-extracted_server.jar` are checked against the pinned digests before use. Server libraries come from the local bundle. No Minecraft data is distributed.
- Only Java Edition 26.3 is supported. No cubiomes dependency. The old pinned revision could not be independently established as suitable here. This build uses Mojang's own noise and structure generation instead.
- Java runs under build in a fresh directory, with offline services, no login listener and no Minecraft save path. Each worker caches the base registries and datapack for the job. Every seed gets fresh storage, dimension bindings, random sequences and a server instance. `-VerifyParallel 4` is the default and accepts 1 through 8. Successfully closed job-created worlds and preload directories are removed. A failed job can retain diagnostic files under build. Java may warn about JOML Unsafe access.

## Profiles and recovery

Edit numeric defaults in `profiles/defaults.properties` or add a named profile. Use a new `-RunName` after a change. The standard configuration is 32 blocks from world spawn to treasure, 40 from every valid player start, 96 to entry, 64 to wood and 8 for nearby ruin lava. Strict changes 40 to 32. Maximum search radii accepted by the CLI are 256. The default uses 8 active Java processors, up to 5 GiB Java heap, a 1,024-seed batch, CPU native windows and **no trade limit**.

- `-Threads 6 -Batch 512` adjusts the pools and batch size. For range searches `-Gpu` computes the noise origin and treasure window together on CUDA (`nativeMs` includes both, `originMs` is zero). It overlaps one upcoming preparation batch with world checks. The GPU can be slower on small batches due to process startup and transfers. Timing columns for overlapped work can sum to more than wall time.
- `-TradeCap 72` is an explicitly lossy range profile. It keeps seeds with 16 pearls by trade 72. It does not cap the reported time to obsidian. The list verifier bypasses all filters. `-SkipNetherGate` bypasses the early Nether bounding test. `-Limit 5` stops after five candidate seeds. Raise the limit or pass zero to continue.
- `-Gear 4` reserves four ingots from the total budget, charging buried gold first. This budgets the cost without proving the player can equip boots before aggro. The default reserve is zero. No endgame, food, string, fire resistance or piglin-count threshold is enabled.
- `runs/<name>/` contains a fingerprint, settings, progress, timing, committed observations and reports. The lock prevents a second worker in the same checkout. A changed source/config/list fails closed under the old name. A new run name starts a fresh journal. The match limit can change on resume.
- Each committed file is written atomically after verification. On recovery the contiguous journal rebuilds the reports and `next.txt`. A partial file cannot advance the cursor. A crash can repeat an unfinished batch. List mode uses a zero-based next index after deduplication. Range mode uses a signed seed. The timing columns count the original scanned batch even if a pause commits only a prefix. The worker checks for 2 GiB free space. Always finish a pause before closing or rebuilding.

## Reading the outputs

| File | Meaning |
| --- | --- |
| seeds.txt | One candidate per line, ranked. Empty is a valid outcome. |
| top-five.csv | Best qualifying scope for each of the first five candidates. |
| verified.csv | Generated observations and best classification. Includes failures. Range mode keeps detailed rows from the seven-iron stage onwards. List mode keeps every row. |
| routes.csv | Best geometry per resource scope, treasure and bastion. Includes near misses, full-bastion diagnostics and pending island routes. |
| near-misses.csv | Seeds without a passing restricted scope. A miss can reflect incomplete modelling. |
| commits/*.done | Atomic observations, including alternative entries, chest contents, gold, template bounds, portal comparisons and spawner positions. |
| timing.csv, status.txt, next.txt | Filter survivors, timings, elapsed throughput, ETA and next work. |

Coordinates use X Y Z. A wood coordinate is followed by @ and horizontal distance. The exit gives the lower corner of the generated portal opening. The player's final fractional position may differ. For a chest with c regular obsidian, the first qualifying trade is the later of the sixteenth pearl and the (20 − c)th regular obsidian, with negative requirements treated as zero. Crying obsidian and repair supplies never enter that budget.

The heuristic estimates trade time at six seconds per wave of ten adults, Overworld horizontal travel at 5.6 blocks/s and Nether travel at 4 blocks/s. It adds 0.45 seconds per block of Nether elevation, 0.2 per block between treasure and entry, 0.75 per cast block, two seconds for no TNT and one second for under seven treasure gold. These are ranking assumptions. Time gathering resources, moving around walls, waiting for piglins, finding water and lighting the portal can dominate the result. See the raw coordinates before practising.

## Implementation and evidence

### Why the search still uses vanilla

CUDA finds the origin chunk and possible treasure. The server then resolves the actual spawn using generated terrain. Its first usable column can depend on water, trees, structures and collision shapes. The new CUDA preliminary surface calculation is an input to terrain generation. It cannot determine the final standable block. The native spawn selector currently needs those block flags supplied separately.

In range mode a world with no placement attempt inside the actual spawn radius skips the barter simulation and randomized player-start checks. Other survivors still need biome, chest, portal and Nether checks. List mode always retains full diagnostics. See [the terrain checks](docs/SPAWN-CUDA.md) for the two independent tests and [the bounded benchmarks](docs/BENCHMARKS.md) for timings.

- Native C++17 and CUDA share signed-seed-safe arithmetic for Java's legacy LCG, salted random spread, weighted Nether selection order, xoroshiro128++, sequence-key mixing, bounded draws and loot amounts. Enchant rolls consume extra draws. The full seed is used for every case. Legacy truncation occurs only inside the LCG.
- The treasure window surrounds the actual 26.3 generator origin and covers the server's 11×11 spawn chunk spiral plus the configured distance. It evaluates all possible treasure chunks. The pinned decoration step and index give 30000, worldgen uses xoroshiro and the chest itself uses a seeded legacy generator. A zero loot seed is retained. The native test checks actual unpacked chests.
- Vanilla checks the terrain biome at the structure's actual generation point. The Nether filter uses generation of jigsaw bounds and fortress throne pieces, with conservative envelopes. Full verification checks real spawn, the server's player-position and collision routines plus fallback, actual loot, both portal axes, generated templates and a blaze entity at the spawner. Fortress generation is serial because of shared mutable piece weights.
- The Java 25 class-file API creates a private, in-memory copy of the installed portal site selector that suppresses its three final block writes. Each alternative sees the same terrain. The first exit is compared against an actual vanilla placement after observations. Disagreement disqualifies the candidate. The game JAR stays untouched. The first check does not validate every alternative independently.
- The CPU/GPU trace includes item index, quantity, trade number, cumulative generator calls and both state words. It is checked against the installed table and fresh RandomSequence. The first case also calls PiglinAi directly, as does each generated world recheck until both targets are reached without chest obsidian.

## Known limits

This is a research scanner. A passing row still needs a real playthrough. Full-bastion and island budgets are diagnostic only. Restricted scopes cover template groups. Actual walkability, chest and gold access, inventory timing and safety remain unverified. Adjacent triples use chest groups and a proximity check. Gap quality, precise left/right labels and optimal alternate gap paths are pending. Piglin snapshots can omit entities while chunks load. They do not predict adult recruitment or arrivals at 10/15/20 seconds. The score never treats these snapshots as measured recruitment. Custom waypoints, AI simulation and travel pathfinding are pending.

Lakes use connected, top-exposed, same-height source blocks and a bank test. Repaired frames use an inferred dominant plane, nearby obsidian and lava, a minimum of two retained required blocks, base height near the chest, and a vanilla shape check on an overlay. The search is bounded around the chest, and a larger or buried alternative can be missed. Exposure, source reachability, corner supplies, ignition, bucket casts, prior linkage, terrain clearance and the exact player crossing point still require manual checks. Tree detection uses stacked log blocks near the surface in the scanned area. The search does not exhaust every tree beyond its edge. Some viable layouts are grouped by projection. Fixed-order chunk generation can still change vegetation, banks and mob snapshots across runs. All rejections should be treated as scoped results until validated on broader unfiltered ranges.

# Spawn and treasure CUDA work

## Corrected starting point

`native/main.cpp` is already compiled by NVCC into `gpu.exe`. `Gate.prepare()`
invokes its `window <radius>` command when searching with `-Gpu`. It uses
the shared `core.hpp` implementation of placement and initial treasure loot.
The correct invocation is `window 32`, not `window 0 5`.

The separate `cuda_window.cu` prototype was removed: it guessed iron counts,
omitted distance checks and incorrectly encoded seed/coordinates and output indices.
It was never part of the build. No heuristic loot checks should be used.

The alleged mismatch for seed `-548859918` used invented coordinates.
`fixtures/Latest-21.csv` records treasure at (-23,65,25), chunk (-2,1),
with 12 iron, 4 gold and 0 TNT. This is not evidence of an RNG discrepancy.
The placement threshold 167773 / 2^24 is approximately 1%, not 1.33%.

## Added validation

`Test-Treasure.ps1` feeds all 27 historical chest positions to the CPU and GPU
`chests` command. It compares iron/gold/TNT against CSV observations and compares
the complete CPU/GPU output, including the loot RNG seed. `Test.ps1` runs this
after building. Coordinates supplied to the command are chunk minimum block
coordinates, using floor division for negative positions.

This checks loot for supplied positions; it does not prove a chest generates
there or predict spawn.

Validation executed: `Test.ps1` passed CPU and CUDA builds, 27/27 historical
loot checks on each backend, CPU/GPU output comparisons, 564 seeds × 320 trades
(180,480 Java-reference comparisons), 18 portal checks and the 55-seed gate.
Evidence: `build/test-cuda-treasure.log` and
`build/tests/3e5cd77a9f564b4597af0ab7382016f4`.
This run did not use `-Worlds`; full world verification was not rerun.

## Spawn dependency traced from local 26.3 bytecode

`build/MinecraftServer.dump`, `setInitialSpawn`, offsets 68–363:

1. Obtain the generator's noise-derived origin chunk.
2. Set a fallback at origin minimum X/Z + (8,8), using generator spawn height
   (or WORLD_SURFACE if that height is below minimum Y).
3. Walk the 121-step chunk spiral, offsets in [-5,5].
4. Select the first non-null `PlayerSpawnFinder.getSpawnPosInChunk` result.
5. Retain the fallback if none succeeds.

Thus the existing [-80,95] block envelope covers these chunk positions and
the fallback. Reducing it to the origin chunk requires proving that chunk
has a valid spawn; observing that in 55 fixtures is insufficient.

## Native terrain-to-spawn path

`build/gpu.exe spawn 32` runs one warp per job, with no JVM or verification
pass. `32` is the inclusive horizontal treasure radius (1–256). Input is
whitespace-separated, repeating `seed originChunkX originChunkZ fallbackY count`
followed by `count` chunks in vanilla spiral order (1–121). Supply the resolved
fallback height. Each chunk has 256 column strings in X-major, Z-inner order.
Each character is one lowercase hexadecimal digit from Y=-64 upward:
1 non-air, 2 material blocks motion, 4 fluid present, 8 full UP collision face.
Combine bits; omit trailing air, using `0` for an empty column.

`native/spawn.hpp` computes the three heightmaps and applies the Overworld
`getLevelRespawnPos` fluid and support rules. Warp ballots preserve first-hit
order. An exhausted partial spiral returns `seed need-terrain`; only 121
unsuccessful chunks permit fallback. Otherwise output is `seed x y z step`
(zero-based, fallback 121), then groups of `chestX chestZ rng iron gold tnt`
for placement attempts. These are potential chests, pending biome and physical
generation. RNG zero requires special handling before treating loot as final.

`Test-Spawn.ps1` passed six synthetic cases on each backend including the
last spiral chunk, fallback, water, and negative-coordinate treasure placement.

## Seed-to-origin path in range searches

`Search.ps1 -Gpu` calls `gpu.exe seed-window 32` (radius configurable) with
signed seeds on stdin. Output is `seed originChunkX originChunkZ` followed by
the usual window triples. The origin stays on device between the two kernels.
Only the test harness compares with Java; GPU searches do not recompute origins.

`native/origin.cuh` initializes 46 Perlin layers in shared memory per seed.
The paired octave frequencies and float amplitudes come from the pinned 26.3
Overworld `NormalNoise.create` stacks. Keep `--fmad=false` to preserve rounding.
The host builds seed-independent radial offsets once per invocation. CUDA scores
quart-aligned climate samples against both spawn targets, using unrounded block
coordinates for the distance term. Each pass retains the earliest score on ties.

This origin is the spiral center, not a player spawn. The remaining dependency
for the spawn kernel is generating the terrain block predicates, including
fluids and collision surfaces. Range searches still use the conservative window
and Java biome, Nether and world checks.

# AGENTS.md — SeedFinder2

## Switching between Codex and OpenCode

These are project chat commands. When the user's entire message is one of
these words (case-insensitive, with or without a leading slash), open the
corresponding Markdown file and follow its body in the current session.

- `handoff` runs [.opencode/commands/handoff.md](.opencode/commands/handoff.md).
  Save the state and stop coding.
- `resume` runs [.opencode/commands/resume.md](.opencode/commands/resume.md).
  Verify the checkout and continue the active engineering task.

Both commands work in the same local SeedFinder2 checkout. They never imply
starting a seed scan, changing providers, spending money, committing or pushing.
When switching agents, only one agent should be editing or building at a time.
Keep the current section of HANDOFF.md up to date at meaningful milestones so
the next agent can recover even after an unexpected quota cutoff. Earlier
snapshots and reported test results are historical evidence. Prefer live Git
state, current project files and the user's latest direction.

## Permanent project instructions

SeedFinder2 is an existing Minecraft Java Edition 26.3 speedrunning seed finder. Continue the current checkout; never treat it as a request to start over. This file is the durable project contract for OpenCode, Codex and other coding agents. Explicit new user instructions can amend it. Do not quietly weaken requirements to improve acceptance rates or speed. Preserve the code, results, saves, user edits and Git history. If requirements conflict with the implementation, record the difference and fix it rather than silently altering the spec.

### Environment and workflow

- Windows; Ryzen 7 5800X (8 cores/16 threads), RTX 4060 8 GB, 32 GB RAM. Previously installed CUDA 13.4, VS 2022 Build Tools, Clang, PowerShell 7 and Microsoft JDK 25. Discover actual executable paths/versions; keep paths portable. Check the local Fabric Loom 26.3 cache for the exact vanilla server and libraries. Java Edition only; no Bedrock or older-version shortcuts.
- Previous cubiomes fork/revision: `xpple/cubiomes` at `c46948910da94c7a1cd4747ac1db78474dc1a531`. Inspect the existing checkout, patches and version coverage before relying on it. Pin and document dependencies, version-specific data and hashes where relevant.
- Inspect `git status`, branch, history, existing README/build/test scripts and any user changes before editing. Use the existing build system and code conventions unless a measured, documented improvement warrants changing them. Discover exact commands from the checkout and write them into README or existing build docs after testing.
- Build working code, not just suggestions. Keep changes small and reversible; add focused regression tests and run applicable existing tests. Do not invent test outcomes or benchmark results. If a tool/hardware/source is unavailable, report it and continue with what can actually be validated.
- No unattended long searches, full-range rescans, destructive resets/cleans, history rewriting, deleting datasets/saves, publishing, pushing or changing remotes without explicit authorisation. Local commits of reviewed, scoped changes are acceptable when requested or clearly part of the active task; never include unrelated user work. GitHub account: `SFRGamesYT`. No Copilot dependency. Keep credentials, private paths, Minecraft binaries, generated worlds, caches and search outputs out of Git. Small approved regression fixtures and source documentation may be committed.
- Maintain a usable Windows launcher and reproducible builds. Keep CPU/GPU memory and worker concurrency bounded. Do not run local LLM inference concurrently with CUDA performance measurements. Do not change global software settings or install system-wide dependencies without permission.

## Multi-model collaboration (OpenCode)

Use the maximum **useful** model diversity within the user's existing subscriptions and free tiers, without creating paid usage. Do not assume account entitlements, model names, free status or provider availability. Discover actual models and confirm they work; use genuine distinct model assignments, not only separate conversations of one model. Never reveal credentials, send secret files to agents/providers, or circumvent usage limits. External providers can have different data policies: keep task context minimal, and avoid transmitting private data unless authorised. No paid fallback without explicit permission.

- Lead engineer: owns plan, integration, acceptance gates and conflict resolution. Use a strong reasoning/coding model and reserve premium quota for difficult decisions and final reviews.
- Specialists: exact vanilla 26.3 source/RNG, native algorithms, CUDA, Overworld, Nether, route feasibility, test engineering, performance and documentation. Independent correctness auditor must be a separate model when available and read-only by default.
- OpenCode project agent files belong in `.opencode/agents/` or the installed version's supported location. Merge configuration, do not clobber unrelated settings. Use the installed version's schema and explicit accessible model identifiers. Keep secrets out of config; model/provider availability documentation belongs in `docs/MODELS.md` or an existing equivalent. Smoke-test assignments and report actual model invocations and fallback reasons. Do not pretend a configured but unused model participated.
- Parallelise independent research and read-only reviews; partition write ownership or use isolated worktrees for code changes. Lead is sole integrator. Avoid nested delegation loops, duplicative agents, races on shared build/cache/output files, and concurrent heavyweight benchmarks. Give each agent bounded tasks with inputs, output expectations, allowed paths and stop conditions.
- Require reviewers to give exact source paths/symbols/lines, assumptions, counterexamples and test proposals. Decide disagreements using the 26.3 implementation and measured tests, never majority vote. Reviewers must not silently change production code or run destructive commands. Each subagent must have appropriate permissions in its own configuration; do not assume it inherits restrictions. Keep shell commands and data access scoped.
- If a model fails or rate-limits, use a confirmed free/included alternative or the lead; report the reduction in diversity. Prioritise finished correct work over maximising the raw number of calls. Do not require a particular AI provider for the resulting seed finder to run.

## Correctness and removal of routine vanilla verification

The target is native CPU/CUDA for the normal search path. Vanilla is the oracle and fallback, not a permanent mandatory per-seed check for stages whose equivalence has been established. Retain the ability to re-run exact vanilla 26.3 checks for testing, debugging, unresolved cases and configurable audit sampling. No false negatives is the engineering goal; never claim universal correctness solely from finite empirical tests.

For every filter, record its classification: exact, conservative (may retain false positives but cannot reject a qualifying seed under the stated assumptions), heuristic (ranking/opt-in only), or unresolved. A hard rejection must have a justified exact or conservative condition. Derive it from the exact version's implementation, with an explicit domain, seed width, arithmetic, rounding, RNG call order, state and exceptional cases. Compare CPU/GPU/reference outputs and sample rejected seeds with an independent reference. Include randomized tests, fixed historical examples, boundary inputs, same-low-48-bit/different-upper-bit seeds, negative coordinates and alternate routes. On disagreement, disable unsafe rejection or route uncertain cases to the oracle. Finite tests support but do not replace reasoning about equivalence.

When porting a vanilla check, first establish a reproducible baseline and enumerate the exact facts it establishes. Replace only those facts covered by the new implementation. Compare per-stage outcomes and final route eligibility, including rejects. Remove mandatory vanilla calls only for covered behavior, never merely because native results look plausible. Keep a verifier mode to diagnose mismatches and version changes. Label candidates, geometry-confirmed cases, resource-feasible routes and actual playable route tests distinctly. Rank heuristics must not become mandatory conditions without approval.

Prioritise moving the treasure/spawn distance check earlier: a previous report found 125 of 136 generated vanilla worlds failed that condition. Verify this observation before optimising; use safe spawn bounds or exact native spawn/chest prediction, not origin-based shortcuts. Measure reduction in expensive verification and end-to-end time on an identical range, config and hardware. Profile before CUDA porting; CPU is acceptable when faster for irregular work.

## Durable project memory

Use existing documentation if present; otherwise maintain `docs/PROGRESS.md` (verified current state and next actions), `docs/BENCHMARKS.md` (reproducible runs and hardware), `docs/DECISIONS.md` (decisions, evidence and limitations), and `docs/MODELS.md` (actual roles/model IDs and setup). Avoid duplicating the permanent requirements below. At session start inspect these and the actual code. At session end update only what changed, record tests/commands and honest limitations, and leave the repo resumable from a fresh agent session. Do not treat historical notes as freshly verified facts.

## Detailed search specification

The following requirements preserve the original SeedFinder2 specification; the stage descriptions are milestones to audit and continue, not instructions to restart implemented work.

## Search architecture and milestones

1. Native CPU reference plus CUDA. First build a correct, deterministic reference for Java RNG, structure placement and the fresh-world piglin barter sequence using the exact 26.3 implementation and loot data. Cross-check against vanilla before enabling hard rejection. Port the cheapest selective filters to CUDA and compare GPU vs CPU vs vanilla, including individual trade numbers, amounts and RNG consumption. Cover buried treasure placement, Nether structure candidates, variants and fortress pieces as practical. Benchmark each filter's cost and rejection rate. Use lower 48 bits only for stages proven equivalent. Keep full signed 64-bit world seeds throughout including negatives, boundaries, zero and seeds sharing low bits. Avoid unsafe origin-based or arbitrary gold-budget cutoffs. A 60- or 72-trade cap is an optional speed profile, never a default requirement.
2. Move expensive verification into independent native calculations where profitable. Investigate actual buried treasure loot RNG, biome and spawn algorithms, surface lava attempts and cavities, ruined portal templates and chests, fortress spawner locations, bastion jigsaw layout, gold and chest loot. Benchmark CUDA vs CPU for irregular work. Run GPU batches and CPU workers concurrently with bounded queues and configurable resource limits. Retain uncertain cases for vanilla. Test against unfiltered samples to catch false negatives. The old scanner could miss alternate routes by selecting only one candidate per seed.
3. Use isolated vanilla Java 26.3 worlds as the development oracle, for differential testing and for unresolved final checks. Move routine verification into exact native code once justified; retain a vanilla fallback/reference path. Validate fresh-world deterministic behavior across repeated runs, workers and batch order. Reuse immutable data only when safe. Profile, avoid repeated JVM startup and unnecessary chunk generation, and cap memory. Remove only temporary worlds created by the current job after success. Never modify my Minecraft saves. Distinguish predictions, verified geometry and tested playable routes.

Previously a 50,000-seed batch took about 6 seconds scanning and 30–36 seconds verifying. This was 10 CPU scanning threads followed by Java with 8 active processors. The last registry reuse and portal changes were unfinished. Benchmark wall-clock end-to-end speed, native throughput, survivors at each stage, verification time, RAM and GPU utilization on fixed ranges. Prioritize real speedups without losing valid seeds. No assumed speedup claims.

## Hard requirements and defaults

- Real vanilla world spawn, never assume (0,0). Buried treasure within 32 horizontal blocks of world spawn and within 40 of every valid randomized player start, including fallback. Make both limits configurable, including strict 32 for all starts. Check the actual generated chest and unpack its loot. Minimum 7 iron ingots in that chest. Prefer at least 7 gold ingots and 1 TNT. Accept just 7 iron for a high-quality Nether. Report exact quantities.
- A usable surface lava pool OR repairable ruined portal within 96 horizontal blocks of spawn and every valid player start. Consider multiple entries, both portal axes and multiple Nether targets per seed. Prefer short practical travel from player spawn through treasure, wood and entry, accounting for digging, swimming, obstacles and elevation.
- Wood within 64 horizontal blocks of each of world spawn, treasure and selected entry. Check usable surface trunks with at least two stacked natural logs. Different trees may qualify. Prefer full accessible trees on the route. Record coordinates and distances.
- Lava lake needs at least 10 connected accessible exposed source blocks and practical casting space. Reject underground or flowing lava and failed generation attempts. Verify the proposed portal can actually be built.
- Ruined portal needs an exposed existing frame and real chest. Fit a valid vanilla rectangle in the existing plane with interior 2–21 wide and 3–21 high. Count only normal obsidian in required positions, then regular obsidian from that portal's chest. Allow each remaining missing block to be supplied by one distinct accessible nearby lava source. Start with a configurable 8-block radius for those sources. Reject a repair if crying obsidian blocks a required edge or the interior. Optional corners can stay. Reject blocked, submerged or otherwise impossible routes. Check ignition feasibility and report missing supplies. Simulate the repaired opening and confirm with vanilla portal shape checks. Record base, axis, dimensions, frame blocks, chest obsidian, lava required and source coordinates. Do not reject a valid independent lake route just because a nearby ruin fails.
- Simulate actual vanilla Nether portal placement for the intended build point, axis and Y. Record projection and real exit. Test prior linkage separately if relevant. Exit to usable bastion landmark at most 80 horizontal blocks, Bridge chalice at most 64. Accept all four variants. Identify real landmarks, never rely on structure start coordinates alone.
- Nearest confirmed blaze spawner at most 200 horizontal blocks from the bastion route landmark or trading position. Search all relevant fortress starts and throne pieces. Verify actual block and blaze entity type. Record XYZ, elevation, travel obstacles and practical travel distance. Do not measure from the portal or to arbitrary Nether bricks.
- At least 16 ender pearls from bartering and 20 regular obsidian from accessible bastion chests plus barter drops combined. No crying obsidian. Record trades to 16, trades to both, each pearl roll, chest and barter obsidian separately, and the resources needed at the earliest qualifying trade. Assume a fresh unmodified barter sequence. Verify actual drops on 26.3 and flag anything that depends on prior trades or player actions. Do not count unavailable, duplicate or already spent resources. Keep portal repair obsidian separate.

## Route quality

Evaluate several route budgets separately. Count accessible gold blocks at nine ingots, plus lootable chest gold and craftable nuggets. Include spare buried treasure gold only after reserving any spent on gear. Report when the route depends on those extras. A full-bastion inventory is diagnostic. Don't call it a feasible route unless the resources can be collected on the planned path.

- Treasure A uses ramparts, their chests and the two accessible entrance gold blocks. Avoid the treasure room. Treasure B may use the island and treasure room only if enough adult piglins can realistically be recruited there. Keep untested island routes flagged pending simulation.
- Bridge favors spawning beside the chalice and collecting nearby rampart chests. Identify the actual chalice gold. Report extra gold required beyond it.
- Stables prioritizes adjacent Double Triple ramparts. Detect left/middle and middle/right, their individual chests, gold, nearby gaps and alternate triple-to-gap routes. Prefer two good gaps when available. Check whether the two triples alone suffice. Do not assume 72 ingots plus unknown chest loot is enough.
- Housing favors accessible rampart and normal housing routes. Prefer concentrated piglins, chest access and an easy exit.
- Count adult tradeable piglins recruitable along my actual path. Separate babies, brutes, blocked mobs and distant floors. Eventually simulate my route, aggro, line of sight and pathfinding with vanilla ticks. Report arrivals by 10, 15 and 20 seconds. Start with 15+ excellent, 10–14 good, 6–9 weak, below 6 poor as tunable preferences. Validate route assumptions with me before imposing hard thresholds. Compare accessible piglin counts across variants. Allow custom waypoints.
- Rank primarily by expected time to acquire both loot targets and reach the blaze spawner. Prefer fewer ingots, rapid parallel trades, short Overworld travel, quick first gold, good loot, low vertical costs and safe terrain. Explain scores and uncertainty. Offer a top-five view and route notes. Longer-term optional filters include food, 48 string, fire resistance, stronghold and second portal routing, portal room eyes and End spawn. Keep those off by default.

## Running and resuming

Use a configurable inclusive start and exclusive stop. The old range was [-600000000, 1500000000), 2.1 billion seeds. Paused checkpoint was -524150000 after 75,850,000 completed. Earlier separate run covered [400000000, 500000000). Preserve this as history. Use a new output folder. Provide a continuation profile starting at -524150000 and a full rescan profile because the old filters could miss seeds. Never mix incompatible checkpoints or silently skip unverified work.

Provide double-click Start/Resume, Pause and Count-Seeds launchers in the repo root. Count must work from any working directory and wait for a key. Use Windows-native commands or PowerShell, avoiding MSYS find collisions. Lock duplicate workers. Write atomic checkpoints only after all required checks for the active verification policy have completed (including fallback where necessary), support crash recovery and clean pause, deduplicate signed seeds, protect against low disk space, stop at the bound and offer optional match limits. Keep one ranked seed per line in seeds.txt, detailed verified.csv, route-level output, next.txt, status.txt, timing and rejection summaries, near misses and a config/version fingerprint. Report ETA and progress. Allow rechecking a list without rerunning billions of seeds. Keep output compact and separate from source.

## Regression data

Import the following lists as exact signed integers. Never round via floating point. Reverify every seed under new rules and report why any previously accepted seed fails. These are old observations, not guaranteed positives.

### Latest run — 21 matches

```text
-546579390
-563462311
-532534652
-541943448
-548859918
-590145664
-596418908
-572469624
-568888923
-538772615
-537938828
-555526182
-556315090
-549615547
-581099534
-539497627
-592075060
-591904041
-589713728
-561585282
-586339611
```

### Earlier run — 6 matches

```text
458331847
437560245
475358342
489940541
444916553
437187992
```

### Older experiments — 28 historical seeds under mixed criteria

```text
1032089
1053620
1173107
1203165
1294867
1355426
1493968
15563002
15608590
170588
19616172
2010530
2044642
2066903
2219609
223986
303412
308840255
33542
401491828
401634395
402407
405507639
405832440
434404
5166147
518233
782730
```

### Specific cases to investigate

- -546579390, Stables. Previously 86 trades to both, 12 chest obsidian across two other ramparts, only one triple.
- -568888923, Bridge. Previous exit about 4.24 blocks from chalice, 164 trades to both. Needs extra gold.
- -532534652, Housing. 124 trades to pearls, 155 to both, roughly 28 blocks to bastion and 115 to spawner.
- -572469624, Bridge. Lava passed four of five replays. Diagnose inconsistent results before trusting the verifier.
- -596418908, Housing. 126 trades to both.
- -590145664, adjacent Double Triple. Estimated 83 ingots from the two triples including chests, 134 trades needed. Test full vs restricted route.
- -563462311, Treasure. Estimated 125 ingots in ramparts plus 18 at entrance plus 4 buried treasure gold, 144 trades to both. Verify whether the route works with gear expenses.
- -548859918, previously accepted ruined portal subsequently rejected by unfinished repair logic. Inspect actual frame and chest. Test all orientations, incomplete sides, crying obsidian in corners vs opening, flowing lava and one-source-short cases.
- 437560245, older Treasure. 109 trades, 9 iron, 9 gold, 4 TNT. 308840255 had only 2 gold and should not fail solely on gold. 5166147 previously returned only 15 pearls at its old budget. 782730 previously had only 3 iron.

If supplied, Latest-21.csv, Ranked-21.csv and Earlier-6.csv are historical references. Reproduce the old positives and negatives before claiming speedups. Explain any differences. Run real tests on the user’s hardware when accessible. Report exact commands, how to resume, test results, remaining limitations and what changed. Do not rebuild Stage 1 merely because this historical specification describes it.



## Latest historical regression snapshot

The separate `SeedFinder2-55.csv` contains 55 distinct historical evaluations, six labelled `candidate`: `-596418908`, `-572469624`, `-568888923`, `-563462311`, `-548859918`, `308840255`. The latest Codex report stated 180,480 CPU/CUDA/vanilla comparisons passed and 55/55 seeds rechecked. These reports are handover evidence, not current test results or proof of playable routes. Keep the original CSV unchanged if available, compare its per-seed statuses with fresh outputs and explain differences. Use the exact 55 IDs above even if the CSV cannot be located. Do not manufacture missing historical values. Recruitment, pathfinding and portal construction/accessibility were reported incomplete; verify against the code. Initial GitHub publication was requested previously but not confirmed. Inspect local history and remote; do not publish automatically.

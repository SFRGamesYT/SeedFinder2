---
description: Save SeedFinder2 progress for the next agent and stop
---

Prepare this SeedFinder2 checkout for another agent. Read AGENTS.md and
the current section of HANDOFF.md. Finish or safely pause your own edits.
Leave unrelated jobs, user changes, saves and search checkpoints untouched.

1. Inspect the current branch, recent commits, staged and unstaged diffs and
   relevant untracked source files. Check which builds or tests are still
   running. Preserve partial work if the session is ending.
2. Update the current section of HANDOFF.md in place. Keep it short. Record
   the date, goal, completed changes, key files, pending edits, failed approaches,
   blockers, running jobs and the next concrete step with its acceptance test.
   Mark unknowns explicitly. Preserve the historical section and other authors' notes.
3. Update docs/PROGRESS.md with new evidence. Update docs/BENCHMARKS.md,
   docs/DECISIONS.md and docs/MODELS.md only where facts changed. Include exact
   commands, results and known failures. Distinguish CPU, actual GPU and vanilla
   tests. Never claim unrun checks, simulation or compilation as hardware evidence.
   Keep secrets, private paths, raw logs and chat transcripts out of these files.
4. From PowerShell in the repo root run `.\AgentState.ps1 handoff`.
   If unavailable, record the git status and HEAD manually. Check the final diff.
5. Report the saved state, any still-active job and the next step in a few lines.
   Stop here. Do not start more work, launch a search, commit or push.

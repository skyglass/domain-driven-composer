---
name: create-backlog-issue-and-pr
description: Add a new issue to the backlog from a description, create its GitHub issue N, implement it on branch issue<N>, move the changeset to doc/changesets/<version>/ under number N, and open a pull request that the user merges manually. Use when the user types "create backlog issue and pr described by -- <description>" or asks to create a new issue and a PR for it in one go.
argument-hint: "-- <description>"
---

# Create a backlog issue and its pull request

The user asked for the whole flow, so this skill is the exception to the
`manage-issues` "create" rule that stops after adding a backlog issue.

**Never merge the pull request.** The user reviews and merges it manually.
Do not push to `main`.

## Start and finish

Start from the facts: run `scripts/workflow-state.py` and use its JSON
(branch, issue and changeset, open tasks, planning audit, acceptance
evidence, previous merge, next backlog issue, recommendation) instead of
working the state out by reading (ADR-11). When this skill's request and
the recommendation disagree, say so before acting. Finish with the workflow
handoff of `doc/developer_guide.md` ("Workflow handoff").

## Steps

1. **Add the backlog issue** with `manage-issues` "create" from the
   description: `doc/backlog/<NNN>-<slug>.md`, with `<NNN>` one higher than
   the highest backlog number, and all its sections derived from the
   requirements and design. Never renumber other backlog files.
2. **Run the `create-pr-for-backlog-issue` steps** for that changeset:
   create GitHub issue `N`, branch `issue<N>` from `origin/main`, **resolve
   every entry of `doc/design/open_issues.md` with the user first**
   (`manage-issues` "resolve open issues": confirmed backlog issue, entry
   moved to `doc/design/resolved_issues.md`; wait for the confirmation and
   do nothing else on the pull request until then), **review the whole
   changeset for gaps and improvements** (`manage-issues` "review for
   gaps": report every missing piece with a scenario and a proposed
   resolution, and every improvement with its benefit and cost, wait for
   the user's confirmation, and apply it), implement,
   complete (the changeset moves to
   `doc/changesets/<version>/<N zero-padded>-<slug>.md`), commit, push, and
   open the pull request with a concise human-readable summary, factual
   validation, and a final standalone `Closes #<N>` line; never paste raw
   command output, agent transcripts, or generated logs into its metadata.
   Read the result with `gh pr view` before checking the PR build, then fix
   every failure until all checks are green, and fix the warnings of the
   green run ("Check the PR build"). The new
   backlog file is created on the `issue<N>` branch, so it is part of the
   pull request.
3. **Report** the backlog number, the issue and PR links, the final check
   status, and stop.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.

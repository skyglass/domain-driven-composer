---
name: follow-the-reference-project
description: Catch up with the reference project before planning - read what it delivered since the last look (its plan, its completed changesets, its latest commits), compare it with this project's phase and next issue, and propose what to adopt, reorder, or simplify. Use at the start of every session's planning, before every gap review and planning audit, before writing or reordering backlog issues, and when the user mentions the reference project.
---

# Follow the reference project

The maintainer builds this project after a reference project that is further along the same path: clients that use a
gateway as if it were their database, logins with the client's own OpenID token, asynchronous SQL, and replicable
virtual schemas on a transaction log. This project follows its progress and adopts what it proved, for PostgreSQL and
the other database plugins (maintainer, 2026-12-09).

**Never write the reference project's name or location** in code, comments, commits, documents, or skills: always "the
reference project". Where it is lives only in the agent's local memory, which git does not track; if the memory has no
entry, ask the maintainer.

## Steps

1. **Find it** from the local memory entry "reference project".
2. **Read what changed** since the last look: its plan (milestones, outcomes, next issues), the changesets completed
   since then (goal and acceptance evidence), and its latest commits.
3. **Compare** with this project's current phase (`PLAN.md`, "Delivery sequence") and the next issue:
   * what it proved that this project still plans, and the issue that should adopt it;
   * what it learned the hard way (database issues, failed assumptions, decisions it reversed) that changes an issue
     here;
   * what it found unnecessary for its first milestone, which this project can defer too.
4. **Report** at most five findings, each with the backlog issue it changes and the proposed change, and wait for the
   maintainer's confirmation before editing the backlog (`manage-issues`). Name what the reference project proved by
   its outcome, never by its name.

## The three phases (maintainer, 2026-12-09)

All three are OS-1, which ends with working demos.

1. A working prototype: Java, Python, and Go clients through the gateway, logging in with their own token, with
   asynchronous SQL and asynchronous transactions.
2. Replicable virtual schemas that replicate through a transaction log.
3. Event sourcing on top: the composer's annotations, generated repositories, and generated SQL.

A finding never pulls phase-3 work before phases 1 and 2 are done.

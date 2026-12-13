---
name: follow-the-reference-project
description: Synchronize this project's backlog plan with the reference project's implemented issues and its plan - map every issue it completed to this project's issue that adopts it (or record why none does), compare its order of next issues with PLAN.md, answer design questions from its implementation before asking the maintainer, and propose the backlog changes. Use always, at the start of every planning, gap review, planning audit, and next-issue review, before writing or reordering backlog issues, before asking the maintainer a design question, and when the user mentions the reference project.
---

# Follow the reference project

The maintainer builds this project after a reference project that is further along the same path: clients that use a
gateway as if it were their database, logins with the client's own OpenID token, asynchronous SQL, and replicable
virtual schemas on a transaction log. This project follows its progress and adopts what it proved, for PostgreSQL and
the other database plugins (maintainer, 2026-12-09).

**Never write the reference project's name or location** in code, comments, commits, documents, or skills: always "the
reference project". Where it is lives only in the agent's local memory, which git does not track; if the memory has no
entry, ask the maintainer.

## Always synchronize (maintainer, 2026-12-09)

"Always synchronize the backlog plan with the reference project's implemented issues." This is not a one-time
catch-up: every planning step starts here, and a plan that was not synchronized is not ready.

## Steps

1. **Find it** from the local memory entry "reference project".
2. **List what it completed** since the date of PLAN.md's line "Synchronized with the reference project's implemented
   issues on <date>": every changeset it completed (goal, design, acceptance evidence), its plan's line of next issues,
   and the issue in progress.
3. **Map every completed issue** onto this project's backlog, in a table: its outcome (never its name or number) ->
   this project's issue that adopts it (done, planned, or **missing**) -> what differs (database, order, scope). An
   outcome that does not apply here (a feature of its database that PostgreSQL does not need) gets the reason.
4. **Compare the order:** its next issues and the order it delivered its foundation (for example: route by schema
   configuration, pass the protocol through, log in with the client's own token, DBA fixtures at once, probe change
   capture, replicable virtual schemas with SQL, intake checks, the journaled write path) against `PLAN.md`'s line.
5. **Answer design questions from its implementation first:** before asking the maintainer how to build something
   (a parser, a protocol, a marker, a refusal, a test fixture), read how the reference project built it and propose the
   same approach for PostgreSQL. Ask the maintainer only what the reference project does not answer, or where this
   project deliberately differs.
6. **Report** every missing outcome and every order difference as a gap with the backlog issue it changes or adds, and
   wait for the maintainer's confirmation before editing the backlog (`manage-issues`). After applying, update the date
   of PLAN.md's line "Synchronized with the reference project's implemented issues on <date>".

## The three phases (maintainer, 2026-12-09)

All three are OS-1, which ends with working demos.

1. A working prototype: Java, Python, and Go clients through the gateway, logging in with their own token, with
   asynchronous SQL and asynchronous transactions.
2. Replicable virtual schemas that replicate through a transaction log.
3. Event sourcing on top: the composer's annotations, generated repositories, and generated SQL.

A finding never pulls phase-3 work before phases 1 and 2 are done.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.

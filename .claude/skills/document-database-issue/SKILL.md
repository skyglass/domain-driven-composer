---
name: document-database-issue
description: Record a bug, limitation, or surprising behavior of a supported database (PostgreSQL for now), its JDBC driver, its wire protocol, or its Docker image in doc/design/postgresql_database_issues.md, with the versions, the exact error, minimal steps to reproduce, the workaround, and what in this project depends on it. Use whenever a database behaves differently from its documentation or from what a design assumed - in a probe, a test, a failed apply, or a CI run - and when a supported database version changes.
---

# Document a database issue

`doc/design/postgresql_database_issues.md` is the one place that says what each supported database really does where it
differs from its documentation or from our assumptions. Designs and ADRs link to its entries (`DB-<n>`) instead of
restating them.

## When

* A database, its JDBC driver, its wire protocol, or its image behaves differently from its documentation or from
  what a design, a dialect plugin, or a test assumed.
* A supported version changes (`constr~supported-database-versions~1`): recheck every entry of that database.

## Steps

1. **Reproduce it minimally**, on the shared test container (`manage-test-docker`) in a schema of your own, or, when
   it needs other server settings, in a disposable container. Never change the shared container's settings.
2. **Name the database and the versions:** server, JDBC driver, image tag, and the gateway's commit.
3. **Classify it:** `BUG` (contradicts the documentation), `LIMITATION` (an unsupported feature the database reports
   as such), or `SURPRISE` (documented, but against what we assumed).
4. **Record the exact error** (SQLSTATE and message), the steps to reproduce as SQL, the workaround, and the ADRs,
   dialect methods, and tests that depend on it.
5. **Pin it with a test** where it matters (a `*StudyIT` of the dialect plugin), so a database upgrade that changes the
   behavior fails the build.
6. **Report upstream only with the user's agreement.** It is an outward-facing action, and the report must contain no
   data of the project or its users.

An entry that no longer reproduces gets `Resolved in <version>` and stays for the record.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.

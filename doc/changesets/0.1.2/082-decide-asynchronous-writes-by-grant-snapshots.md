# GH-82 Decide Asynchronous Writes by Grant Snapshots

**Milestone:** OS-1

## Goal

Refuse at intake an asynchronous write the client's own role may not make, because the applier writes with the
gateway's apply login, which acts for no one: a snapshot of the client role's grants, read from `pg_catalog`, decides
before the answer (ADR-146; split from `buffer-asynchronous-writes-of-a-schema-in-the-gateway`, G1 and G3 of its gap
review, maintainer, 2026-12-14, after the reference project).

## Design (gap review confirmed by the maintainer, 2026-12-17)

* **Where the snapshot lives (G1):** in phase 1 the snapshot is not an aggregate (Build order). A leader-only job reads
  the grants every `sgc.gateway.authorization.snapshot-interval` and records them as instance-group entries, as the
  reference project does: `grant-snapshot` holds the whole resolved snapshot and is written only when its digest
  changed, and `grant-snapshot-refreshed` holds the time of each successful refresh, so every instance knows the age
  without a new snapshot. Every instance decides from the entries it received. A refresh that cannot read PostgreSQL
  keeps the last snapshot. The snapshot stays in the instance group, also in phase 3 (ADR-77).
* **Whose grants (G2):** the grants on the tables of the registered buffered schemas, for every role that holds them:
  directly, through `PUBLIC`, through role membership with its `INHERIT` flag, and as owner. A superuser or a
  `BYPASSRLS` role is allowed.
* **The snapshot answers as PostgreSQL does (G3):** an asynchronous write needs `USAGE` on its schema, the table or
  column privilege of its kind (`INSERT`, `UPDATE`, `DELETE`), `SELECT` on the columns it reads (`WHERE`,
  `RETURNING`), and `USAGE` on the sequences its column defaults use. An asynchronous write into a table with row-level
  security is refused with an error code of its own, because the snapshot cannot evaluate a policy. A differential test
  checks each case against the snapshot and as the real role in PostgreSQL, in a transaction that is rolled back.
* **The session's role (G4):** the role is the session's login role. An asynchronous write after `SET ROLE` or `SET
  SESSION AUTHORIZATION` in the session is refused with an error code.
* **The answer:** intake refuses a write the role may not make with PostgreSQL's `42501` and an error code, and
  buffers nothing; after `snapshot-max-age` it answers "grants not known" with a retryable error code. The gateway
  never revokes anything; PostgreSQL decides every synchronous statement alone. The user guide's warning that
  asynchronous writes are not checked against the client's grants is removed.
* **One entry per schema, read at once when missing (maintainer, 2026-12-17: "confirm a"):** the instance group holds
  one `grant-snapshot` entry per (reference, schema), written only when that schema's grants changed, and one
  `grant-snapshot-refreshed` entry per reference with the time of each refresh and the schemas it read. A schema
  without an entry, such as one registered at its first asynchronous write, is read at once from the catalog, and its
  entry is proposed before the write is decided; each entry stays well under the 64 KiB of an entry.
* **Settings (G6):** `sgc.gateway.authorization.snapshot-interval` defaults to `10s` and
  `sgc.gateway.authorization.snapshot-max-age` to `60s`; the tests use `1s` and `5s`.

## Dependencies

* `buffer-asynchronous-writes-of-a-schema-in-the-gateway`

## Demo Slice (Rewind Bank)

A `payments-feed` role without `INSERT` on `card_feed` is refused at intake, and nothing is buffered.

## Acceptance Criteria

* The scenarios of `grant-snapshot-refresher` and `read-query-authorizer` (`req~client-authorization~1`) pass,
  rewritten to ADR-146, to Rewind Bank (`payments-feed`, `card_feed`), and to the instance group (G5);
  `read-query-authorizer` proves that a read runs as the client's own role (`SELECT current_user`).
* An asynchronous write the client's role may not make, directly, through `PUBLIC`, or through a role, is refused at
  intake with `42501` and nothing is buffered; a grant or a revoke reaches intake within the snapshot interval.
* The differential test shows that the snapshot answers as PostgreSQL does for each case of G3; a table with row-level
  security and a write after `SET ROLE` are refused with their error codes.
* A snapshot older than `snapshot-max-age` decides nothing: the gateway reads the grants at once, and refuses
  asynchronous writes with a retryable error code while the catalog cannot be read (maintainer, 2026-12-17: "confirm").
* ADR-146 is `draft`, rewritten to the instance-group entries, with its `Needs` and tests.

## Tasks

- [x] Pass the session's role through every wrapper of `ProtocolSession` and `ClientStatements`, test fixtures
  included, so no scenario breaks quietly on a default method (A8, handoff of the reference project, maintainer,
  2026-12-17: "confirm all").
- [x] Specify the scenarios; rewrite ADR-146 to the instance-group entries and promote it to `draft` with its evidence.
- [x] Write the snapshot job, its instance-group entries, the check at intake, and the differential test.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected` (passed: verify 494 s, coverage gate, Grype; afterwards `W-SGC-128` to `130`, rechecked), and Sonar in the final pre-merge check (the six findings of this change fixed; five older ones outside it remain); record the acceptance evidence.

## Trace Targets

* req~client-authorization~1
* dsn~grant-snapshot-as-events~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, ADR-58, ADR-77, ADR-145, ADR-146, the scenarios of `req~client-authorization~1`,
`PostgresqlStructureCatalog`, the user guide's warning on asynchronous writes, the reference project's grant snapshot
(one replicated snapshot entry and a refresh entry, a differential probe against its database).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion maps to the scenarios of `req~client-authorization~1` or to ADR-146 | |
| trace-targets-exist | REQUIRED | PASS | both exist | |
| dependencies-done | REQUIRED | PASS | the buffered writes are merged (GH-70) | |
| open-questions-resolved | REQUIRED | PASS | G1 to G6 confirmed by the maintainer, 2026-12-17 | |
| scope-stays-in-bounds | FLAG | PASS | time travel of the snapshot moves to phase 3 (G1) | |
| failure-paths-tested | FLAG | PASS | a refused write, an unreadable PostgreSQL, an old snapshot, row-level security, `SET ROLE` | |
| scales-without-architecture-change | FLAG | PASS | the snapshot reaches every peer through the instance group | |
| events-stay-the-source-of-truth | FLAG | PASS | instance-group entries, written only on change | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1: no aggregate yet (Build order) | |

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The `grant-snapshot-refresher` and `read-query-authorizer` scenarios pass on Rewind Bank and the instance group | `GrantSnapshotRefresherUseCaseAcceptanceTest` (5 scenarios, `card_feed`, `payments_feed`), `ReadQueryAuthorizerUseCaseAcceptanceTest` (`SELECT current_user`), in `GatewayCucumberIT`: 42 scenarios of the four affected features, 0 failures | Verified |
| A write the role may not make, directly, through `PUBLIC`, or through a role, is refused with `42501` and nothing is buffered; a grant or revoke reaches intake within the interval | acceptor scenarios `refuses-a-write-the-clients-role-may-not-make` and `accepts-a-write-the-clients-role-may-make-through-a-role`; `refresher-records-a-revoked-grant`; `PostgresqlStructureCatalogIT.theCatalogLoginReadsTheGrantsAsPostgresqlResolvesThem` (`PUBLIC`, role membership); `GrantSnapshotRefresherUseCaseTest` | Verified |
| The differential test agrees with PostgreSQL for each case of G3; row-level security and `SET ROLE` are refused with their codes | `GrantSnapshotDifferentialIT`: 11 cases, 0 failures; acceptor scenarios `refuses-a-table-with-row-level-security` (`E-SGC-123`) and `refuses-a-write-after-the-session-changed-its-role` (`E-SGC-124`); `PostgresqlWireProtocolServerTest` (role read from PostgreSQL) | Verified |
| An old snapshot decides nothing; while the catalog cannot be read, the write is refused with a retryable code | `grant_snapshot.feature` (`refuses-an-old-snapshot`, `covers-only-the-tables-and-columns-it-knows`) in `DomainClassCucumberTest`; `GrantSnapshotRefresherUseCaseTest.readsAtOnceWhenTheSnapshotDoesNotKnowTheTableAndKeepsItWhenTheCatalogCannotTell`; the `@Slow` acceptor scenario `refuses-a-write-while-the-grants-are-not-known` stays `@pending` | Verified |
| ADR-146 is `draft` with its `Needs` and tests | `dsn~grant-snapshot-as-events~1` `Status: draft`, `Needs: impl, utest, itest`; trace: no defects | Verified |

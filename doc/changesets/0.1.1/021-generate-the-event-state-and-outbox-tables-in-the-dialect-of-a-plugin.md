# GH-21 Generate the Event, State, and Outbox Tables in the Dialect of a Plugin

**Milestone:** OS-1

## Goal

Generate the DDL of every aggregate's tables at build time, in the dialect of the chosen database plugin, so the developer writes no DDL and the core stays database-neutral.

## Design (proposed, to be confirmed with the maintainer)

* `sgc-database-spi` defines `SqlDialect` with `createTables(AggregateDescriptor)`, the type mapping, and its `ServiceLoader` lookup by `-Asgc.database`; a build without it, or with an unknown plugin, is refused with `E-COMP-7`, listing the plugins on the processor path.
* `sgc-database-postgresql` implements it: `<aggregate>_event` range-partitioned by `recorded_at`, primary key `(stream_id, version, recorded_at)`, with the partitions of the next 12 months and a default partition, and `<aggregate>_stream(stream_id, version)` that keeps one version per stream (ADR-70, DB-7); `<aggregate>_state` with typed columns, `version`, and `valid tstzrange` with an exclusion constraint per identity (ADR-71); `<aggregate>_idempotency`; `<aggregate>_outbox`.
* Type mapping of the PostgreSQL dialect: `TEXT` `text`, `INTEGER` `bigint`, `DECIMAL(p,s)` `numeric(p,s)`, `BOOLEAN` `boolean`, `TIMESTAMP` `timestamptz`, `UUID` `uuid`, `JSON` `jsonb`.
* The processor writes one migration per aggregate, `db/migration/sgc/V1_<n>__sgc_<aggregate>.sql`, numbered in the order of the aggregates' names (maintainer, 2026-12-09: a shared `V1` would collide), in a Flyway location of its own, with its own history table, so it never collides with the application's migrations; versions beyond `V1` come when the domain schema has versions (`evolve-the-domain-model-without-breaking-older-clients`).
* The exclusion constraint needs `btree_gist`, which the DBA creates with the roles and grants (ADR-58); the migration checks it and refuses with a message that names the statement the DBA runs. The test's DBA fixture creates it.
* The Rewind Bank demo and the user guide's example add `-Asgc.database=postgresql` and the plugin to the annotation processor path; the demo annotates `Transfer` and `TransferRequested` as Rewind Bank's model describes them, so its demo slice has both aggregates.

## Dependencies

* `describe-aggregates-with-annotations-and-compile-a-domain-schema`
* `share-one-postgresql-container-across-test-jvms`
* `register-background-jobs-and-purge-old-records`

## Demo Slice (Rewind Bank)

`account_event`, `account_state`, `transfer_event`, and their outboxes are generated for PostgreSQL.

## Acceptance Criteria

* The scenarios of `aggregate-table-generator` pass.
* The generated migration runs on the shared PostgreSQL container (`PostgresqlDialectIT`).
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Write `SqlDialect` and the PostgreSQL dialect.
- [x] Generate the migration.
- [x] Write the tests and promote ADR-70 to `draft` (ADR-56 is `draft` already); record DB-7 with its reproduction in
      `PostgresqlDialectIT`.
- [x] Add `-Asgc.database=postgresql` to the demo and the user guide.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~generate-the-tables-of-an-aggregate~1
* dsn~database-plugins-behind-spi~1
* dsn~event-table-layout~1

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The scenarios of `aggregate-table-generator` pass | `ComposerCucumberIT`, 12 scenarios with the three of `aggregate-table-generator` (the type mapping as 7 examples), `[at]` tags on `AggregateTableGeneratorUseCaseAcceptanceTest`, passed on 2026-12-09; `AggregateTableGeneratorUseCaseTest`, `DatabasePluginsTest` (`E-COMP-7`), `FilerMigrationWriterTest`, and `PostgresqlDialectTest` passed; `scripts/local-ci.sh --affected --sonar` and its recheck passed: 94.1% unit coverage of the 12 changed classes, Sonar without issues or hotspots, Grype clean | Verified |
| The generated migration runs on the shared PostgreSQL container (`PostgresqlDialectIT`) | `PostgresqlDialectIT`, 4 tests on the shared container: 12 monthly partitions and a default one, one version per stream, no overlapping states, the idempotency table and outbox, `E-PG-1` without `btree_gist`, and DB-7 reproduced; `[itest -> dsn~event-table-layout~1]` (ADR-70 now `draft`) and `[itest -> dsn~database-plugins-behind-spi~1]`; passed on 2026-12-09 | Verified |
| The demo slice's documents or generated artifacts exist and are traced | `sgc-demo` builds with the PostgreSQL plugin and `-Asgc.database=postgresql`, and annotates `Transfer` and `TransferRequested`; `RewindBankTablesIT` (`[itest -> dsn~database-plugins-behind-spi~1]`) finds `V1_1__sgc_account.sql` and `V1_2__sgc_transfer.sql` with `account_event`, `account_state`, `transfer_event`, and their outboxes in the jar; passed on 2026-12-09 | Verified |

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, `doc/design/domain/composition/requirements/generate-the-tables-of-an-aggregate/`
(requirement and scenarios), `doc/design/domain/composition/model.md`, `doc/design/architecture_decisions.md` (ADR-56,
ADR-58, ADR-70, ADR-71, ADR-115, ADR-134), `doc/design/postgresql_database_issues.md`,
`doc/backlog/010.4-retry-failed-events-and-route-them-to-dead-letter-channels.md`,
`doc/backlog/029-maintain-the-time-partitions-of-event-tables.md`, the GH-19 changeset and composer code.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | `aggregate-table-generator`'s three scenarios cover `req~generate-the-tables-of-an-aggregate~1`; `PostgresqlDialectIT` proves the migration | |
| trace-targets-exist | REQUIRED | PASS | all three exist | |
| dependencies-done | REQUIRED | PASS | GH-19, GH-11, and GH-6 are completed | |
| open-questions-resolved | REQUIRED | PASS | the gap review's G1 to G7 are applied (maintainer, 2026-12-09); `open_issues.md` has none | |
| scope-stays-in-bounds | FLAG | PASS | the move of the module events went to `010.4`, which has the repositories and dead-letter channels it needs | |
| failure-paths-tested | FLAG | PASS | a build without a plugin (`E-COMP-7`), a missing `btree_gist`, and two saves of one version (DB-7) are refused | |
| scales-without-architecture-change | FLAG | PASS | time partitions for 12 months, then `029`; the stream table is one row per stream | |
| events-stay-the-source-of-truth | FLAG | PASS | the event table is append-only and partitioned by time; the state table is derived | |
| built-as-the-gateways-own-client | FLAG | PASS | the gateway's own aggregates (`011.1`) get their tables from this generator | |

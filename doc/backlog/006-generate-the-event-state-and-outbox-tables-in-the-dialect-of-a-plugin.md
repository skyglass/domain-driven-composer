# Generate the Event, State, and Outbox Tables in the Dialect of a Plugin

**Milestone:** OS-1

## Goal

Generate the DDL of every aggregate's tables at build time, in the dialect of the chosen database plugin, so the developer writes no DDL and the core stays database-neutral.

## Design (proposed, to be confirmed with the maintainer)

* `ddc-database-spi` defines `SqlDialect` with `createTables(AggregateDescriptor)`, the type mapping, and its `ServiceLoader` lookup by `-Addc.database`.
* `ddc-database-postgresql` implements it: `<aggregate>_event` range-partitioned by `recorded_at` with a default partition and the next month's partition (ADR-70), `<aggregate>_state` with typed columns, `version`, and `valid tstzrange` with an exclusion constraint per identity (ADR-71), `<aggregate>_idempotency`, `<aggregate>_outbox`.
* The processor writes `db/migration/V<n>__ddc_<aggregate>.sql`; `<n>` comes from the domain schema's version, so a later schema adds a later migration.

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

- [ ] Move the gateway's module events from Spring Modulith's publication registry onto its generated outbox, their
      processed marks onto the generated idempotency table, and failed publications onto `DeadLetter` aggregates
      (ADR-115); point the record purge of `register-background-jobs-and-purge-old-records` at the new tables, drop the
      registry's tables by a migration, and mark ADR-134 superseded.
- [ ] Write `SqlDialect` and the PostgreSQL dialect.
- [ ] Generate the migration.
- [ ] Write the tests and promote ADR-56 and ADR-70 to `draft`.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~generate-the-tables-of-an-aggregate~1
* dsn~database-plugins-behind-spi~1
* dsn~event-table-layout~1

## Planning Audit

Overall: PENDING

Sources read: none yet; the first workflow step of this issue completes the audit.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PENDING | | |
| trace-targets-exist | REQUIRED | PENDING | | |
| dependencies-done | REQUIRED | PENDING | | |
| open-questions-resolved | REQUIRED | PENDING | | |
| scope-stays-in-bounds | FLAG | PENDING | | |
| failure-paths-tested | FLAG | PENDING | | |
| scales-without-architecture-change | FLAG | PENDING | | |
| events-stay-the-source-of-truth | FLAG | PENDING | | |
| built-as-the-gateways-own-client | FLAG | PENDING | | |

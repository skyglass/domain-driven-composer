# Keep the Event History in Apache Iceberg with PostgreSQL as Analytical Backup

**Milestone:** OS-2

## Goal

Add Apache Iceberg as the second database provider (maintainer, 2026-12-07): an aggregate's event history, the only
source of truth, lives in Iceberg tables, append-only and time-partitioned, and PostgreSQL keeps the derived state and
an analytical copy of the history as the backup that SQL tools, reports, and the gateway's synchronous reads use.

## Design (proposed, to be confirmed with the maintainer)

* **An Iceberg provider** of `define-a-pluggable-database-provider-spi`, passing its compatibility kit: an Iceberg REST
  catalog, the client's own OpenID token forwarded to the catalog where it supports OAuth2 (for example Apache Polaris or
  Lakekeeper), so the catalog authorizes (ADR-145), and a query engine for SQL on the tables, chosen by a probe
  (candidates: Trino, Spark, DuckDB, Apache DataFusion).
* **Event history in Iceberg:** the composer generates, for the Iceberg dialect, `<aggregate>_event` as an Iceberg table
  partitioned by recording day and by `partition_no` (ADR-140), written append-only; an expected-version check and
  idempotency keys keep each save one atomic Iceberg commit (ADR-117). Iceberg's snapshots give as-of reads of the
  history (ADR-93).
* **PostgreSQL as analytical backup:** the state, current, history, and link tables, the typed event views, and a copy
  of each event table live in PostgreSQL, derived from the Iceberg history by the replication of
  `replicate-a-journaled-schema-to-a-subscriber-database` with chained checksums (ADR-80); when Iceberg is down,
  reads continue from PostgreSQL, and every PostgreSQL table can be rebuilt by replaying the Iceberg history
  (`constr~event-sourcing-integrity~1`).
* **The driver and the protocol** are unchanged: `jdbc:ddc://...?provider=iceberg` reads and writes through the same
  WebSocket protocol.
* A decision for the history store, `proposed`, follows the engine probe.

## Dependencies

* `connect-with-the-jdbc-driver`
* `replicate-a-journaled-schema-to-a-subscriber-database`
* `generate-the-event-state-and-outbox-tables-in-the-dialect-of-a-plugin`

## Demo Slice (Rewind Bank)

Rewind Bank's account history is kept in Iceberg; Ben's reports read the PostgreSQL backup, and Dana rebuilds a
PostgreSQL table from the Iceberg history.

## Acceptance Criteria

* The Iceberg provider passes the compatibility kit, with a forwarded Keycloak token at the catalog.
* A save is one atomic Iceberg commit; a conflicting save is refused; a resend is applied once.
* PostgreSQL's copy equals the Iceberg history by checksum, reads continue while Iceberg is down, and a rebuilt table
  equals the one before.
* The engine probe's result and the decision are recorded.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [ ] Probe the catalog and the query engines; record the decision as an ADR.
- [ ] Write the Iceberg provider and the Iceberg dialect of the generated tables.
- [ ] Write the replication of the history to PostgreSQL and the rebuild.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* dsn~pluggable-database-providers~1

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

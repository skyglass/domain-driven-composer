# Probe Iceberg REST Catalogs for Multi-Table Transactions

**Milestone:** OS-2

## Goal

Prove which Iceberg REST catalogs carry what the event history needs, before any provider code depends on it.

Context (maintainer, 2026-12-07): in OS-2, Apache Iceberg keeps the event history, the only source of truth, and
PostgreSQL is its analytical backup. The gateway is the SQL engine; it reaches any Iceberg catalog only through the
Iceberg REST Catalog specification and requires its multi-table transactions (ADR-154).

## Design (proposed, to be confirmed with the maintainer)

* Against Lakekeeper, Apache Polaris, and Nessie in containers, with MinIO as storage, through Iceberg's Java REST
  catalog client only: does `GET /v1/config` list `POST /v1/{prefix}/transactions/commit`; does a multi-table commit
  apply atomically; does a commit fail as a whole on `assert-ref-snapshot-id` and on a conflicting partition; how long
  does a commit take, alone and with 10 to 1,000 transactions in one batch; how many files does a batch leave; does the
  catalog accept a forwarded Keycloak token and vend storage credentials scoped to the client
  (`X-Iceberg-Access-Delegation: vended-credentials`); and on object storage (MinIO here, Amazon S3 and S3 Express One
  Zone in the AWS run), the write and read rates per partition with `write.object-storage.enabled`, so no prefix is hot.
* Results to `doc/experiments/iceberg-catalogs.md` and `doc/design/database_issues.md`. If no catalog carries
  multi-table transactions, the work stops and the maintainer decides.

## Dependencies

* `connect-with-the-jdbc-driver`

## Demo Slice (Rewind Bank)

None of its own: it decides which catalog the demo runs.

## Acceptance Criteria

* Each question has its answer per catalog, backed by a test (`IcebergCatalogProbeIT`, `Slow`).
* The supported catalogs and the demo's catalog are decided with the maintainer.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [ ] Write the probe against the three catalogs, and the experiment document.
- [ ] Record the database issues found.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run the probe and the trace; record the acceptance evidence.

## Trace Targets

* dsn~iceberg-through-the-rest-catalog-specification~1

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

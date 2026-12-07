# Probe a Customer's Iceberg REST Catalog for Multi-Table Transactions

**Milestone:** OS-1

## Goal

Prove, before any provider code depends on it, that a customer's Iceberg REST catalog carries what the transaction log
needs, on the storage port of ADR-155.

Context (maintainer, 2026-12-07): a customer's existing Iceberg installation becomes a replicable virtual schema; the
customer's REST catalog keeps the tables, the Iceberg log decides every write, and PostgreSQL databases are the
reference and the subscribers that follow it (ADR-154). The demo runs Apache Polaris on SeaweedFS (ADR-155).

## Design (proposed, to be confirmed with the maintainer)

* The storage port of ADR-155 with its filesystem and S3 implementations, a `SeaweedFsFixture` and a `PolarisFixture` in
  the testing framework, and the contract test against the filesystem, SeaweedFS, and (in the AWS run) Amazon S3.
* Against Apache Polaris on SeaweedFS, through Iceberg's Java REST client only: does `GET /v1/config` list the
  transactions endpoint; does a commit of several tables apply atomically and fail as a whole on
  `assert-ref-snapshot-id`; how long does a commit take, alone and with 10 to 1,000 log entries; how many files does a
  commit leave; does Polaris accept a token of our Keycloak realm.
* Results to `doc/experiments/iceberg-rest-catalog.md` and `doc/design/database_issues.md`. A failed result stops the
  work for the maintainer's decision.

## Dependencies

* `connect-with-the-jdbc-driver`

## Demo Slice (Rewind Bank)

None of its own: it decides how the demo's existing Iceberg installation runs.

## Acceptance Criteria

* Each question has its answer, backed by a test (`IcebergRestCatalogProbeIT`, `Slow`).
* The storage port's contract test passes on the filesystem and on SeaweedFS.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [ ] Write the storage port, its two implementations, the fixtures, and the contract test.
- [ ] Write the catalog probe and the experiment document; record the database issues found.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run the probe and the trace; record the acceptance evidence.

## Trace Targets

* dsn~iceberg-transaction-log-with-postgresql-replicas~1
* dsn~object-storage-behind-one-port~1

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

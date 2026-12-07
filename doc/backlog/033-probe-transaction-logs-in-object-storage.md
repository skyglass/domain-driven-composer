# Probe Transaction Logs in Object Storage

**Milestone:** OS-1

## Goal

Prove, before any code depends on it, that both formats of the transaction log work on object storage and how fast,
and that a customer's Iceberg namespace can be read as a starting snapshot.

Context (maintainer, 2026-12-07): an exclusive replicable virtual schema has its own transaction log, in object storage,
written only through the gateway; its PostgreSQL reference and subscribers follow it; `BASED ON ICEBERG` copies a
customer's Iceberg namespace once, after which the schema is independent of it (ADR-154, ADR-156). The demo runs Apache
Polaris as the customer's installation, on SeaweedFS (ADR-155).

## Design (proposed, to be confirmed with the maintainer)

* The storage port of ADR-155 with its filesystem and S3 implementations, a `SeaweedFsFixture` and a `PolarisFixture` in
  the testing framework, and the contract test against the filesystem, SeaweedFS, and (in the AWS run) Amazon S3: the
  conditional create, a lost race included.
* The proprietary format: write and read batches of 1 to 1,000 entries; latency per batch; two writers racing for one
  position.
* The Iceberg-compatible format with a probe catalog whose pointers are rows of PostgreSQL: atomic pointer swaps under
  concurrent writers, a swap refused on a changed snapshot, files per batch, orphans after a crash.
* Reading a Polaris namespace as of one snapshot through Iceberg's Java REST client, with a token of our Keycloak realm.
* Results to `doc/experiments/transaction-logs.md` and `doc/design/database_issues.md`. A failed result stops the work
  for the maintainer's decision.

## Dependencies

* `connect-with-the-jdbc-driver`

## Demo Slice (Rewind Bank)

None of its own: it decides how the demo's transaction log and its source installation run.

## Acceptance Criteria

* Each question has its answer, backed by a test (`TransactionLogProbeIT`, `Slow`).
* The storage port's contract test passes on the filesystem and on SeaweedFS.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [ ] Write the storage port, its two implementations, the fixtures, and the contract test.
- [ ] Write the probes of both formats and of the Polaris snapshot; write the experiment document.
- [ ] Record the database issues found.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run the probe and the trace; record the acceptance evidence.

## Trace Targets

* dsn~transaction-log-in-object-storage~1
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

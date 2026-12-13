# Probe Transaction Logs in Object Storage

**Milestone:** OS-1

## Goal

Prove, before any code depends on it, that the proprietary format of the transaction log works on object storage and
how fast, and that a customer's Iceberg namespace can be read as a starting snapshot; the Iceberg format of the log is
probed by `keep-the-transaction-log-in-iceberg-format` after OS-1 (maintainer, 2026-12-09, option B: "confirm b").

Context (maintainer, 2026-12-07): an exclusive replicable virtual schema has its own transaction log, in object storage,
written only through the gateway; its PostgreSQL reference and subscribers follow it; `BASED ON ICEBERG` copies a
customer's Iceberg namespace once, after which the schema is independent of it (ADR-154, ADR-156). The demo runs Apache
Polaris as the customer's installation, on SeaweedFS (ADR-155).

## Design (proposed, to be confirmed with the maintainer)

* The storage port of ADR-155, its implementations, `SeaweedFsFixture`, and the contract test come from
  `keep-objects-in-s3-compatible-storage-behind-one-port`; this issue adds a `PolarisFixture` to the testing framework.
* The proprietary format: write and read batches of 1 to 1,000 entries; latency per batch, measured end to end with
  the batch's metadata committed in the Raft group of `run-one-raft-group-over-the-gateways-instances` (ADR-196) on one
  and on three peers; mixed batches of several logs under `intake/` and their compaction into `logs/` (ADR-156's
  layout); two compactors racing for one position.
* Reading a Polaris namespace as of one snapshot through Iceberg's Java REST client, with a token of our Keycloak realm.
* Results to `doc/experiments/transaction-logs.md` and `doc/design/database_issues.md`. A failed result stops the work
  for the maintainer's decision.

## Dependencies

* `connect-with-the-jdbc-driver`
* `keep-objects-in-s3-compatible-storage-behind-one-port`
* `run-one-raft-group-over-the-gateways-instances`

## Demo Slice (Rewind Bank)

None of its own: it decides how the demo's transaction log and its source installation run.

## Acceptance Criteria

* Each question has its answer, backed by a test (`TransactionLogProbeIT`, `Slow`).
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [ ] Write `PolarisFixture`.
- [ ] Write the probes of the proprietary format and of the Polaris snapshot; write the experiment document.
- [ ] Record the database issues found.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run the probe and the trace; record the acceptance evidence.

## Trace Targets

* dsn~transaction-log-in-object-storage~1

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

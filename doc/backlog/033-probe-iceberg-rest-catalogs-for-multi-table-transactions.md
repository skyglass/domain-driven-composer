# Probe Atomic Saves Across Iceberg on Object Storage and PostgreSQL

**Milestone:** OS-2

## Goal

Prove, before any provider code depends on it, that a save can commit Iceberg files on object storage and PostgreSQL rows
atomically with the gateway as the catalog, and how fast.

Context (maintainer, 2026-12-07): in OS-2 the event history lives in Iceberg tables on object storage (ADR-155), and the analytical
PostgreSQL database holds the current state, the Iceberg catalog, and the permissions; there is no history copy in
PostgreSQL. The gateway is the catalog and the only engine, and a save commits both stores atomically (ADR-154).

## Design (proposed, to be confirmed with the maintainer)

* Iceberg's Java core with a probe `Catalog` (`BaseMetastoreCatalog`) whose pointers are rows of PostgreSQL 18, on the
  storage port of ADR-155: the filesystem implementation, SeaweedFS in a container, and Amazon S3 and S3 Express One Zone
  in an AWS run.
* Questions: does one PostgreSQL transaction swap several tables' pointers atomically under concurrent writers; is a swap
  refused when its expected snapshot changed; what does a crash between the files and the commit leave, and does the
  orphan cleanup find exactly that; how long does a save take, alone and with 10 to 1,000 transactions per batch; how
  many files does a batch leave; and how high are the write and read rates per partition with
  `write.object-storage.enabled`, so that no prefix is hot.
* Results to `doc/experiments/iceberg-atomic-save.md` and `doc/design/database_issues.md`. A result that fails the
  design stops the work for the maintainer's decision.

## Dependencies

* `connect-with-the-jdbc-driver`

## Demo Slice (Rewind Bank)

None of its own: it decides whether the demo's history can live in Iceberg.

## Acceptance Criteria

* Each question has its answer, backed by a test (`IcebergAtomicSaveProbeIT`, `Slow`).
* The design of ADR-154 is confirmed or changed with the maintainer.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [ ] Write the storage port of ADR-155 with its filesystem and S3 implementations, a `SeaweedFsFixture` in the
      testing framework, and the contract test against the filesystem, SeaweedFS, and (in the AWS run) Amazon S3.
- [ ] Write the probe catalog, the concurrency, crash, and batch tests, and the experiment document.
- [ ] Record the database issues found.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run the probe and the trace; record the acceptance evidence.

## Trace Targets

* dsn~gateway-as-the-iceberg-catalog~1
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

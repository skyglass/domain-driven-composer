# GH-54 Probe Transaction Logs in Object Storage

**Milestone:** OS-1

## Goal

Prove, before any code depends on it, that the proprietary format of the transaction log works on object storage and
how fast, on SeaweedFS (maintainer, 2026-12-11: "the transaction log on SeaweedFS tested early"). Iceberg is not part
of this issue (maintainer, 2026-12-13: "drop iceberg from 033, keep the SeaweedFS log probe").

Context (maintainer, 2026-12-07): an exclusive replicable virtual schema has its own transaction log, in object storage,
written only through the gateway; its PostgreSQL reference and subscribers follow it (ADR-154, ADR-156), on SeaweedFS
locally and in tests (ADR-155).

## Design (proposed, to be confirmed with the maintainer)

* The storage port of ADR-155, its implementations, `SeaweedFsFixture`, and the contract test come from
  `keep-objects-in-s3-compatible-storage-behind-one-port`.
* The proprietary format: write and read batches of 1 to 1,000 entries; latency per batch, measured end to end with
  the batch's metadata committed in the Raft group of `run-one-raft-group-over-the-gateways-instances` (ADR-196) on one
  and on three peers; mixed batches of several logs under `intake/` and their compaction into `logs/` (ADR-156's
  layout); two compactors racing for one position.
* Results to `doc/experiments/transaction-logs.md` and `doc/design/postgresql_database_issues.md`. A failed result stops the work
  for the maintainer's decision.

## Dependencies

* `connect-with-the-jdbc-driver`
* `keep-objects-in-s3-compatible-storage-behind-one-port`
* `run-one-raft-group-over-the-gateways-instances`

## Demo Slice (Rewind Bank)

None of its own: it decides how the demo's transaction log and its source installation run.

## Acceptance Criteria

Each answer is backed by `TransactionLogProbeIT` (`Slow`, in `ddc-gateway`, beside the instance group's test peers) and
recorded with its numbers and the machine's load average at its start and end; a probe that fails stops the work for
the maintainer's decision.

* The latency of a batch of 1, 10, 100, and 1,000 entries, written to object storage and committed in the instance
  group on one and on three peers (p50, p99), is measured and recorded.
* Mixed batches of several logs under `intake/` are compacted into per-log objects under `logs/`, every entry once and
  in its position's order.
* Two compactors racing for one position: exactly one wins, and the other learns that it lost; nothing is overwritten.

## Tasks

- [x] Write the probes of the proprietary format on SeaweedFS; write the experiment document.
- [x] Record the database issues found: none; SeaweedFS behaved as documented.
- [x] Run the product discovery review before committing a visible change.
- [x] Run the probe and the trace; record the acceptance evidence.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The latency of a batch of 1 to 1,000 entries, uploaded and committed on one and on three peers, measured and recorded | `TransactionLogProbeIT.measuresTheLatencyOfABatchUploadedAndCommittedOnOneAndOnThreePeers` on SeaweedFS, 2026-12-13: p50 15 to 19 ms on one peer, 26 to 50 ms on three, with the load average (`doc/experiments/transaction-logs.md`) | Verified |
| Mixed intake batches compacted into per-log objects, every entry once and in position order | `compactsMixedIntakeBatchesIntoPerLogObjectsEveryEntryOnceAndInOrder`: 12 batches of three instances, 36 per-log objects, every entry once, in order, with an unbroken checksum chain | Verified |
| Two compactors racing for one position: exactly one wins, the other learns it lost, nothing is overwritten | `ofTwoCompactorsRacingForOnePositionExactlyOneWinsAndNothingIsOverwritten`: 20 positions, one `CREATED` and one `LOST_RACE` each, every object holds its winner's bytes | Verified |

## Trace Targets

* dsn~transaction-log-in-object-storage~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, this changeset, ADR-155, ADR-156, ADR-196, `dsn~transaction-log-in-object-storage~1`,
`doc/experiments/object-storage-appends.md`, `doc/experiments/instance-group-throughput.md`,
`config/keycloak/realm-ddc.json`, and the changesets of GH-39, GH-49, and GH-51 (gap review of the merge of GH-51,
2026-12-13, confirmed by the maintainer).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | one criterion per question of the design, each with its recorded answer (G1); the demo-slice criterion is dropped, the issue has none of its own (G2) | |
| trace-targets-exist | REQUIRED | PASS | `dsn~transaction-log-in-object-storage~1` exists, `proposed` | |
| dependencies-done | REQUIRED | PASS | GH-39, GH-49, and GH-51 are completed | |
| open-questions-resolved | REQUIRED | PASS | the Polaris question left with Iceberg (maintainer, 2026-12-13) | |
| scope-stays-in-bounds | FLAG | PASS | a probe of the log's own format on SeaweedFS, without Iceberg | |
| failure-paths-tested | FLAG | PASS | the lost compactor race is an answer of its own | |
| scales-without-architecture-change | FLAG | PASS | one group commits about 24,000 metadata entries a second (`instance-group-throughput.md`); the probe measures the object write per batch | |
| events-stay-the-source-of-truth | FLAG | PASS | no state of its own | |
| built-as-the-gateways-own-client | FLAG | PASS | a probe, no lifecycle | |

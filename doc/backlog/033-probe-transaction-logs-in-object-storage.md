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

Each answer is backed by `TransactionLogProbeIT` (`Slow`, in `ddc-gateway`, beside the instance group's test peers) and
recorded with its numbers and the machine's load average at its start and end; a probe that fails stops the work for
the maintainer's decision.

* The latency of a batch of 1, 10, 100, and 1,000 entries, written to object storage and committed in the instance
  group on one and on three peers (p50, p99), is measured and recorded.
* Mixed batches of several logs under `intake/` are compacted into per-log objects under `logs/`, every entry once and
  in its position's order.
* Two compactors racing for one position: exactly one wins, and the other learns that it lost; nothing is overwritten.
* A Polaris namespace is read as of one snapshot through Iceberg's Java REST client, with a token of our Keycloak
  realm; when Polaris does not accept that token, the probe records how it fails, and the work stops for the
  maintainer.

## Tasks

- [ ] Add a Polaris client to the Keycloak realm (`config/keycloak/realm-ddc.json`), and check that Polaris accepts
      its token before a probe relies on it.
- [ ] Write `PolarisFixture`.
- [ ] Write the probes of the proprietary format and of the Polaris snapshot; write the experiment document.
- [ ] Record the database issues found.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run the probe and the trace; record the acceptance evidence.

## Trace Targets

* dsn~transaction-log-in-object-storage~1

## Planning Audit

Overall: FAIL

Sources read: `AGENTS.md`, this changeset, ADR-155, ADR-156, ADR-196, `dsn~transaction-log-in-object-storage~1`,
`doc/experiments/object-storage-appends.md`, `doc/experiments/instance-group-throughput.md`,
`config/keycloak/realm-ddc.json`, and the changesets of GH-39, GH-49, and GH-51 (gap review of the merge of GH-51,
2026-12-13, confirmed by the maintainer).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | one criterion per question of the design, each with its recorded answer (G1); the demo-slice criterion is dropped, the issue has none of its own (G2) | |
| trace-targets-exist | REQUIRED | PASS | `dsn~transaction-log-in-object-storage~1` exists, `proposed` | |
| dependencies-done | REQUIRED | PASS | GH-39, GH-49, and GH-51 are completed | |
| open-questions-resolved | REQUIRED | FAIL | whether Polaris accepts a token of our Keycloak realm is unknown, and the realm has no Polaris client (G3) | the task "Add a Polaris client to the Keycloak realm", done first |
| scope-stays-in-bounds | FLAG | PASS | a probe; the Iceberg format of the log stays with `keep-the-transaction-log-in-iceberg-format` | |
| failure-paths-tested | FLAG | PASS | the lost compactor race and a refused Polaris token are answers of their own | |
| scales-without-architecture-change | FLAG | PASS | one group commits about 24,000 metadata entries a second (`instance-group-throughput.md`); the probe measures the object write per batch | |
| events-stay-the-source-of-truth | FLAG | PASS | no state of its own | |
| built-as-the-gateways-own-client | FLAG | PASS | a probe, no lifecycle | |

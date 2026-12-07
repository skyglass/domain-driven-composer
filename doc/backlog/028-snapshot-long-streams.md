# Snapshot Long Streams

**Milestone:** OS-2

## Goal

Keep snapshots of long streams small and current across several gateway and application instances: retention, pruning, and snapshots of process managers. Configured snapshots themselves are in OS-1 (`rewind-and-replay-from-configured-snapshots`).

## Design (proposed, to be confirmed with the maintainer)

* Retention per aggregate (`ddc.snapshots.<aggregate>.keep`), pruning by a leader-only job (ADR-29), and snapshots of `@ProcessManager` instances; `verify` checks snapshots against replays.
* State checkpoints (ADR-110) of a partition are retained and pruned by its owner's policy; on Iceberg, retention is a
  job of `maintain-the-iceberg-tables-with-leader-only-jobs`.

## Dependencies

* `rewind-and-replay-from-configured-snapshots`

## Acceptance Criteria

* Snapshots beyond the retention are pruned, and a rewind to any retained time still equals a replay from the first event.

## Tasks

- [ ] Write the retention, the pruning job, and process-manager snapshots, with tests.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* none yet; the issue specifies its requirement first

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

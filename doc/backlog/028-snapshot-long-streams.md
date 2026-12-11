# Snapshot Long Streams

**Milestone:** OS-2

## Goal

Keep snapshots of long streams small and current across several gateway and application instances: retention, pruning, and snapshots of process managers. Configured snapshots themselves are in OS-1 (`rewind-and-replay-from-configured-snapshots`).

## Design (proposed, to be confirmed with the maintainer)

* Retention per aggregate (`ddc.snapshots.<aggregate>.keep`), pruning by a leader-only job (ADR-29), and snapshots of `@ProcessManager` instances; `verify` checks snapshots against replays.
* State checkpoints (ADR-110) of a partition are retained and pruned by its owner's policy.
* Snapshots stay off by default (ADR-110, E8); the user guide first shows how to keep a stream short (a period that
  closes, such as a statement month, starting a new stream), and snapshots only for a stream that cannot be.
* A metric of events per stream with a warning threshold, and a period end that closes a long stream with a terminal
  event and starts a new one carrying the balance forward, before snapshots (ADR-110, ADR-198, T6).

## Dependencies

* `rewind-and-replay-from-configured-snapshots`

## Acceptance Criteria

* Snapshots beyond the retention are pruned, and a rewind to any retained time still equals a replay from the first event.

## Tasks

- [ ] Write the retention, the pruning job, and process-manager snapshots, with tests.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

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

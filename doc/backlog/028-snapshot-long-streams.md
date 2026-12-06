# Snapshot Long Streams

**Milestone:** OS-2

## Goal

Load aggregates with long streams quickly from snapshots that are themselves derived and rebuildable.

## Design (proposed, to be confirmed with the maintainer)

* A generated `<aggregate>_snapshot` table every N events; `load` starts from the latest snapshot; `verify` checks snapshots against replays.

## Dependencies

* `keep-events-as-the-only-source-of-truth`

## Acceptance Criteria

* A load of a 10,000-event stream reads at most N events after the snapshot.

## Tasks

- [ ] Write the snapshot generation and its tests.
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

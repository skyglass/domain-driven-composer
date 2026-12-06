# Replay Events into Event Handlers

**Milestone:** OS-1

## Goal

Let the event processors of a client application handle events in global order from a kept position, and reset and replay them, from the start or up to a time.

## Design (proposed, to be confirmed with the maintainer)

* `ddc-client` gets `EventProcessor`: it reads the event tables by global position, calls the `@EventHandler` methods, and stores its position as an event-sourced aggregate of the application (a generated table).
* `reset()` calls the `@ResetHandler` methods and replays from position 0; `replay(upTo)` stops at a time (ADR-81).
* Work is split into segments by stream hash, claimed with an expiring claim in the database, so several application instances process in parallel (ADR-87).

## Dependencies

* `keep-events-as-the-only-source-of-truth`

## Demo Slice (Rewind Bank)

`account-summary` resets and replays, split into segments.

## Acceptance Criteria

* The scenarios of `event-processor-replayer` pass.
* The demo slice works at its test level, and its scenarios are no longer `@pending`.

## Tasks

- [ ] Write the processor and its tests.
- [ ] Promote ADR-81 to `draft`.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~replay-events-into-event-handlers~1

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

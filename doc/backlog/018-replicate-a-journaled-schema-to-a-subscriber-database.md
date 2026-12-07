# Replicate a Journaled Schema to a Subscriber Database

**Milestone:** OS-1

## Goal

Journal every committed transaction of a journaled schema on the reference and apply it to a subscriber database in commit order, exactly once.

## Design (proposed, to be confirmed with the maintainer)

* `ReplicationPort` in the SPI; the PostgreSQL plugin reads committed transactions with logical decoding (`pgoutput`, a publication of the journaled schema's tables, a replication slot) under the DBA-provided replication role.
* `replication` appends each transaction as a `JournalEntry` event in the configuration database (ADR-62) and applies entries to each `Subscriber` (an event-sourced aggregate) with its applied position in the same transaction (ADR-64); one instance applies (ADR-63, one instance in OS-1).
* The generated migrations run on the subscriber before any apply.

## Dependencies

* `deliver-events-to-their-channels`
* `check-the-provided-grants-at-readiness-and-report-health`

## Demo Slice (Rewind Bank)

`@component`: every bank transaction reaches `pg-replica`.

## Acceptance Criteria

* The scenarios of `subscriber-applier` pass with two PostgreSQL containers (`Slow`, `SecondDatabase`).
* The demo slice works at its test level, and its scenarios are no longer `@pending`.

## Tasks

- [ ] Write the replication port and its PostgreSQL implementation.
- [ ] Write `JournalEntry`, `Subscriber`, the apply job.
- [ ] Report the replication lag as the freshness of each replicated data product (ADR-127,
      `measure-the-service-levels-of-every-data-product`).
- [ ] Promote ADR-62, ADR-63, ADR-64 to `draft`.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~replicate-journaled-schemas-to-subscribers~1
* dsn~journal-in-configuration-database~1
* dsn~applied-position-in-subscriber~1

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

# Collect Time Series in a Time-Series Schema

**Milestone:** OS-3

## Goal

Let sensors, telco events, and application metrics write many small rows per second into PostgreSQL without a message broker, through a time-series schema that buffers, batches, partitions by time, keeps rollups, and drops old data (review of the reference setup, maintainer, 2026-12-08).

## Design (proposed, to be confirmed with the maintainer)

* A schema mode of ADR-173 built on the buffered writes and the time partitions (`maintain-the-time-partitions-of-event-tables`), with declared rollups and retention.

## Dependencies

* `buffer-asynchronous-writes-of-a-schema-in-the-gateway`
* `maintain-the-time-partitions-of-event-tables`

## Demo Slice (Rewind Bank)

Card authorizations of Rewind Bank are collected per second, rolled up per hour, and dropped after the retention.

## Acceptance Criteria

* High-rate small writes are applied in batches, rolled up, and expired as declared.

## Tasks

- [ ] Write the schema mode, the rollups, the retention, and the tests.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* dsn~schemas-declared-only-with-sql~1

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

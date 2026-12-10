# Maintain the Time Partitions of Event Tables

**Milestone:** OS-2

## Goal

Keep the time partitions of every event table ahead of time and report their sizes, as a leader-only job.

## Design (proposed, to be confirmed with the maintainer)

* A job creates next month's partitions and moves rows out of the default partition (ADR-29).

## Dependencies

* `run-several-gateway-instances-with-one-replication-leader`

## Acceptance Criteria

* No event is ever written to the default partition in normal operation.

## Tasks

- [ ] Write the job and its tests: it keeps the partitions of the next 12 months, which the generated migration creates
      until then (ADR-70), and moves rows of the default partition into their monthly partitions.
- [ ] Drop the data of a time-series schema older than its declared retention (`collect-time-series-in-a-time-series-schema`, maintainer, 2026-12-08).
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

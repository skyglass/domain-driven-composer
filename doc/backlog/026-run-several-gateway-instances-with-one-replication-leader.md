# Run Several Gateway Instances with One Replication Leader

**Milestone:** OS-2

## Goal

Run two or more gateway instances on one configuration database, with exactly one applying replication, elected by a lease.

## Design (proposed, to be confirmed with the maintainer)

* The lease is an event-sourced aggregate with an expiry (ADR-63); jobs run on the leader only (ADR-29); integration tests start two application contexts.

## Dependencies

* `run-the-first-orientation-scenario-with-rewind-bank`

## Acceptance Criteria

* Two instances serve clients; one applies; stopping it moves the lease within the expiry.

## Tasks

- [ ] Write the lease and leader-only jobs.
- [ ] Write the multi-instance tests.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* dsn~one-replication-leader~1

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

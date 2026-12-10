# Run Several Gateway Instances with One Replication Leader

**Milestone:** OS-2

## Goal

Run two or more gateway instances on one configuration database, with the gateway's actors spread over them: exactly one owner of each reference's journal reader (the replication leader), and the subscribers' appliers in parallel on any instance.

## Design (proposed, to be confirmed with the maintainer)

* The owner of the journal reader holds the lease, an event-sourced aggregate with an expiry (ADR-63, ADR-121); jobs run on their actor's owner (ADR-29); the placement scenario of `gateway-actor-host` passes; integration tests start two application contexts.

## Dependencies

* `run-the-first-orientation-scenario-with-rewind-bank`

## Acceptance Criteria

* Two instances serve clients; one applies; stopping it moves the lease within the expiry.

## Tasks

- [ ] Write the lease and leader-only jobs.
- [ ] Write the multi-instance tests.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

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

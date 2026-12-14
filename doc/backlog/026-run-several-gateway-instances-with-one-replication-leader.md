# Run Several Gateway Instances with One Replication Leader

**Milestone:** OS-2

## Goal

Run two or more gateway instances on one configuration database, with the gateway's actors and partitions spread over them: the 64 partitions in 16 partition groups, each with its own Raft leader (ADR-197), the leaders balanced over the instances, and any instance forwarding a transaction to its partition group's leader (maintainer, 2026-12-11).

## Design (proposed, to be confirmed with the maintainer)

* The one Raft group of OS-1 (ADR-196) becomes 16 partition groups of four partitions each (ADR-197); the leader of a partition group orders and applies its partitions, and the replication leader of a reference is the leader of its partition group, which replaces the lease (ADR-63).
* Leaders are balanced over the instances; adding an instance moves leaders to it, and a partition group moves by a Raft membership change, never by re-hashing.
* Jobs run on their actor's owner (ADR-29, ADR-121); the placement scenario of `gateway-actor-host` passes; integration tests start three instances as child JVMs.
* The replication lease's generation fences the former leader's applies (ADR-201).

## Dependencies

* `run-the-first-orientation-scenario-with-rewind-bank`
* `run-one-raft-group-over-the-gateways-instances`

## Acceptance Criteria

* Three instances serve clients, and every partition group has one leader; stopping a leader elects another within the election timeout, and no partition loses its order.
* Leaders are balanced over the instances, and a fourth instance takes over leaders without a re-hash.
* The property test of `commit-writes-to-the-transaction-log-and-apply-them-to-postgresql` runs again with three real
  peers, and its invariants hold (from the reference project, 2026-12-14).

## Tasks

- [ ] Write the partition groups, forwarding to their leaders, and leader balancing.
- [ ] Write the multi-instance tests.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* dsn~raft-partition-groups~1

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

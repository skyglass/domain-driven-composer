# Keep Every Partition Group on Three Peers and Lose Nothing Acknowledged

**Milestone:** OS-2

## Goal

Every partition group survives the loss of a peer without losing an acknowledged transaction, and a lost peer comes
back without a person: each group keeps three peers, or five, and acknowledges after a majority committed (ADR-196,
ADR-197; maintainer, 2026-12-11).

## Design (proposed, to be confirmed with the maintainer)

* The replication factor is a setting, three by default, five allowed; one peer is refused outside development.
* A peer that was lost rejoins as a listener, catches up from the leader's snapshot and log, and votes again only when
  it is current.
* Chaos tests kill, pause, and cut off peers while clients write, and check that every acknowledged transaction is in
  every database once, in its partition's order.
* **Security:** touches `availability_and_failure_handling.md` (majority loss, a split network); no new threat beyond
  `run-one-raft-group-over-the-gateways-instances`'s.

## Dependencies

* `run-several-gateway-instances-with-one-replication-leader`

## Acceptance Criteria

* Killing any one peer of a three-peer group loses no acknowledged transaction, and writes go on
  (`PartitionGroupChaosIT`, `Slow`).
* A group that lost its majority refuses writes with a mitigation, and resumes when the majority is back.
* A lost peer rejoins as a listener and votes again once it is current.

## Tasks

- [ ] Write the replication factor, the listener rejoin, and `PartitionGroupChaosIT`.
- [ ] Measure the latency of a majority commit against one peer, in the quality goals of
  `define-and-prove-the-products-quality-goals-on-load-profiles`.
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
| events-stay-the-source-of-truth | FLAG | PENDING | | |
| built-as-the-gateways-own-client | FLAG | PENDING | | |
| quality-goals-reachable | FLAG | PENDING | | |

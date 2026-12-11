# Route ddc-jdbc's Writes to Their Partition Group's Leader

**Milestone:** OS-2

## Goal

Save the hop of forwarding: `ddc-jdbc` sends a write straight to the instance that leads its partition group, and any
instance still forwards when the driver's knowledge is out of date (ADR-197; maintainer, 2026-12-11).

## Design (proposed, to be confirmed with the maintainer)

* The gateway tells the driver, on login and on each change, which instance leads each partition group, through the
  gateway's protocol on WebSocket (ADR-152).
* The driver keeps one connection per leading instance it needs, opened with the same login; a write whose leader moved
  is forwarded by the instance it reached, and the driver learns the new leader from the answer.
* Behind Traefik, a direct address per instance is published only when the operator configures one; otherwise the
  driver keeps one connection and the gateway forwards.
* **Security:** touches `impacts_external_interfaces_apis.md` (the leader announcement) and
  `affects_infrastructure_or_configuration.md` (an address per instance); new threat: an announced address that leads
  a driver elsewhere, mitigated by announcing only configured addresses under the gateway's certificate.

## Dependencies

* `run-several-gateway-instances-with-one-replication-leader`

## Acceptance Criteria

* A write reaches its partition group's leader without forwarding when the driver knows it, and with one forward when
  it does not (`JdbcLeaderRoutingIT`, `Slow`).
* After a leader moves, the driver's next write goes to the new leader.

## Tasks

- [ ] Write the leader announcement in the protocol, and the driver's routing.
- [ ] Write `JdbcLeaderRoutingIT`, and measure the saved hop.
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

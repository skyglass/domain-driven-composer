# GH-51 Run One Raft Group over the Gateway's Instances

**Milestone:** OS-1

## Goal

Give the gateway's instances one leader and one order before anything depends on them: the transaction log's order
(`probe-transaction-logs-in-object-storage` and the issues after it) and the leader-only jobs
(`run-scheduled-jobs-on-the-leader-only`) run on the leader of one embedded Raft group that spans every instance
(ADR-196; maintainer, 2026-12-11: "gateway itself must be scalable and have leader-follower election as in raft",
option a: one group over every instance in OS-1).

## Design (proposed, to be confirmed with the maintainer)

* **Apache Ratis 3.3.1, embedded** in each instance, with gRPC between the peers and ratis-thirdparty 1.1.1, as the
  reference project runs it: one Raft group whose peers are the installation's instances, listed in the configuration;
  three peers in the demo and the multi-instance tests, one peer in a single-instance development setup.
* **Where it lives (maintainer, 2026-12-13: "Operations"):** in the operations context and its module: the requirement
  `req~elect-one-leader-among-the-gateways-instances~1` with the use case `instance-leader-elector`, the port
  `InstanceGroup` in `operations.application.port`, the use case `InstanceLeaderElectorUseCase` in
  `operations.application.service`, and the Ratis adapter in `operations.internal.adapter.raft`; no new module or
  context.
* **Settings** `ddc.gateway.instance-group.*`: `instance-id`, `peers` (`<id>@<host>:<port>`, comma-separated; empty for
  a single peer), `port`, `directory`, `election-timeout` (default 1 s to 2 s, Ratis' range), and the installation's
  key store and trusted certificates for TLS, as secret references.
* **A Raft entry holds metadata only:** its kind, the object key, the position and byte ranges of each log in the
  object, the idempotency keys, the checksum, and the saves it refused; the data stays in object storage (ADR-155,
  ADR-156), the configuration in the configuration database (ADR-77). Only this metadata crosses availability zones
  (G2, maintainer, 2026-12-13: diskless, "confirm all").
* **A replicated state machine (G1):** a module registers a state machine with the group; it applies every committed
  entry once, in order, takes snapshots, and is restored from its latest snapshot and the entries after it; it may read
  the objects an entry references, so every peer rebuilds state such as the stream versions of ADR-204 from object
  storage in its own zone. The stream versions themselves are written by
  `save-and-load-an-aggregate-with-a-generated-repository`.
* **Measured (G2):** entries a second and bytes a second through the group on three peers, with batch entries of the
  size ADR-204 produces, recorded in `doc/experiments/`; when one group cannot carry the target, the partition groups of
  `keep-every-partition-group-on-three-peers-and-lose-nothing-acknowledged` are the way out (OS-2).
* **Acknowledgement by a majority:** a proposal completes when a majority stored it; a follower forwards a proposal to
  the leader.
* **Each peer keeps its Raft log and snapshots on its own disk**, under a configured directory; a peer that lost its
  disk rejoins as a listener and catches up from the leader before it votes again.
* **Readiness** needs a known leader; the leader, the term, and the peers are in the readiness details and in metrics.
* **Peers talk over TLS** on a port of their own, which only the installation's instances reach.
* **Security:** touches `affects_infrastructure_or_configuration.md` (the peers' port and directory),
  `availability_and_failure_handling.md` (election, majority loss), `involves_new_dependencies_or_services.md` (Apache
  Ratis), and `tier_segregation_and_trusted_operator_boundary.md` (traffic between instances); new threat: a foreign
  process joins the group or reads its entries, mitigated by TLS between peers with the installation's certificate and a
  peer list from the configuration.
* **Fenced by the term (ADR-201):** the group exposes the leader's term; the first leader-only writes that carry it,
  and its check in the configuration database, come with `run-scheduled-jobs-on-the-leader-only` (G3, maintainer,
  2026-12-13).

### Contract (`contract-derived-before-code`)

* **Precondition of a proposal:** the instance is a peer of the group and the entry's metadata is at most 64 KiB;
  a larger entry is refused before it is sent (`E-GW` code with a mitigation that names object storage).
* **Postcondition of a proposal:** the answer comes only after a majority of the peers stored the entry; it names the
  entry's index and the term it was committed in. A proposal on a follower is forwarded to the leader. Without a
  majority, the proposal fails with an error code and a mitigation, and nothing is acknowledged.
* **Invariants:**
  * at most one leader per term;
  * every peer applies the committed entries in index order, each once, to every registered applier of its kind;
  * an applier's state after a restart equals its state before: its latest snapshot, then the entries after it;
  * an instance is ready only while it knows a leader;
  * a peer that lost its storage votes again only after it caught up as a listener.
* **Transitions of a peer:** starting -> follower or candidate -> leader; follower <-> candidate; leader -> follower
  when a later term appears; a peer without storage in a running group starts as listener -> follower once caught up.
* **Interruption:**
  * before the proposal reached the leader: nothing happened, and the caller may propose again with the same
    idempotency key;
  * after the leader appended it, before a majority stored it: the caller gets no answer; a new leader either commits
    it or drops it, so the caller retries with the same idempotency key, and the applier ignores a key it already
    applied;
  * after the commit, before the answer: the entry is applied everywhere; the retry finds its key already applied;
  * a leader that was only disconnected keeps its term; its later writes are refused by the term fencing of
    `run-scheduled-jobs-on-the-leader-only` (ADR-201).

## Dependencies

* none: it comes right after `keep-objects-in-s3-compatible-storage-behind-one-port` in `PLAN.md`, so that
  `probe-transaction-logs-in-object-storage` measures the real path, Raft and object storage together (maintainer,
  2026-12-11).

## Demo Slice (Rewind Bank)

The Compose environment runs three gateway instances; stopping the leader elects another, and its readiness shows it.

## Acceptance Criteria

* Three instances elect exactly one leader; stopping the leader elects another within three election timeouts
  (`RaftGroupIT`, `Slow`).
* An entry acknowledged by a majority survives killing any one peer, and a proposal on a follower is forwarded to the
  leader.
* An instance that knows no leader is not ready; its readiness details and metrics show the leader, the term, and the
  peers (G5); a peer that lost its disk rejoins as a listener and catches up.
* A registered state machine applies every committed entry once and in order, and after a restart of every peer it
  equals its state before, restored from its snapshot and the entries after it (G1); a follower's state machine that
  reads the objects its entries reference reaches the leader's state.
* An entry crosses between peers as metadata only: its size does not grow with the size of the object it references.
* A peer without the installation's certificate can neither join the group nor read its entries (G4).
* Entries a second and bytes a second through three peers are measured with metadata entries and recorded (G2).
* A single peer runs alone in development.
* The demo slice works at its test level.

## Tasks

- [x] Write the group in the operations module: the port, the Ratis adapter, the metadata entry, the state machine with its snapshots,
      forwarding, TLS between peers, and the peer configuration.
- [x] Measure the group's entries and bytes a second on three peers, and record it in `doc/experiments/`
      (`instance-group-throughput.md`).
- [x] Write `RaftGroupIT` with three child JVMs (`GatewayProcess`), the kill test included.
- [x] Add the leader to readiness and metrics, and three instances to a new Compose environment of the gateway
      (`config/gateway/compose.yml`, with `scripts/instance-group-certificates.sh`).
- [x] Add the threat to the security assessment with its decision.
- [x] Promote ADR-196 to `draft` with its evidence.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| Three instances elect exactly one leader; stopping the leader elects another within three election timeouts | `RaftGroupIT` (`Slow`, three `GatewayProcess` JVMs with mutual TLS): `everyInstanceShowsTheSameLeaderInItsReadiness`, `theOthersElectAnotherLeaderWhenTheLeadersJvmIsKilled`, green on 2026-12-13; scenarios "Elect exactly one leader and show it on every instance" and "Elect another leader when the leader stops" | Verified |
| An entry acknowledged by a majority survives killing any one peer, and a proposal on a follower is forwarded to the leader | scenario "Keep an acknowledged entry when an instance is lost" (proposed on a follower, the leader stopped, the entry applied on the survivors) | Verified |
| An instance that knows no leader is not ready; readiness and metrics show the leader, term, and peers; a peer that lost its disk rejoins as a listener and catches up | scenarios "Report not ready while no leader is known" and "Let a peer that lost its storage catch up before it votes"; `InstanceGroupHealthIndicatorTest` (details and the four gauges) | Verified |
| A state machine applies every committed entry once and in order, and after a restart of every peer equals its state before; a follower that reads the referenced objects reaches the leader's state | scenario "Restore the applied state after every instance restarts"; `RatisInstanceGroupTest.restoresItsStateFromTheSnapshotAndTheEntriesAfterIt`, `InstanceGroupStateMachineTest.appliesAResentEntryOnce`; `InstanceGroupObjectReadingTest.everyPeerReadsTheReferencedObjectsAndReachesTheSameState` (256 KiB objects in file-system object storage) | Verified |
| An entry crosses between peers as metadata only | scenario "Refuse an entry that is larger than metadata" (`E-DDC-59`, 64 KiB limit); `InstanceGroupObjectReadingTest` (entries carry the key, not the 256 KiB object) | Verified |
| A peer without the installation's certificate can neither join the group nor read its entries | scenario "Refuse a peer without the installation's certificate"; `InstanceGroupSettingsTest.refusesSeveralPeersWithoutTls`; `InstanceGroupConfigurationTest` (`E-DDC-64`, `E-DDC-62`) | Verified |
| Entries a second and bytes a second through three peers are measured with metadata entries and recorded | `InstanceGroupThroughputBenchmarkTest` (tag `Benchmark`), `doc/experiments/instance-group-throughput.md`: 24,213 entries/s at 256 B with 128 in flight, about 180 MiB/s at 64 KiB | Verified |
| A single peer runs alone in development | scenario "Run a single instance alone in development"; `InstanceGroupSettingsTest.runsAloneWithoutPeers` | Verified |
| The demo slice works at its test level | `config/gateway/compose.yml` with `scripts/instance-group-certificates.sh`: three instances, gw-1 leader in term 1; after stopping it gw-3 leader in term 2 within about 3.5 s (checked by hand on 2026-12-13); `RaftGroupIT` proves the same at its test level | Verified |

## Trace Targets

* req~elect-one-leader-among-the-gateways-instances~1
* uc~operations.instance-leader-elector~1
* dsn~raft-groups-coordinate-the-gateway~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, `doc/design/architecture_decisions.md` (ADR-52, ADR-149, ADR-155,
ADR-156, ADR-196, ADR-201, ADR-204), the GH-49 changeset and `doc/experiments/object-storage-appends.md`, the backlog
issues that depend on the group (`save-and-load-an-aggregate-with-a-generated-repository`,
`probe-transaction-logs-in-object-storage`, `run-scheduled-jobs-on-the-leader-only`), and the reference project's
object storage work of 2026-12-12 (gap review of `merge-current-pr`, 2026-12-13).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | G1 the state machine, G4 TLS, and G5 readiness and metrics have their criteria; G3 the term fencing moved to `run-scheduled-jobs-on-the-leader-only` (maintainer, 2026-12-13: "confirm all") | |
| trace-targets-exist | REQUIRED | PASS | ADR-196 exists | |
| dependencies-done | REQUIRED | PASS | GH-49 is complete on its pull request | |
| open-questions-resolved | REQUIRED | PASS | G2: an entry may carry a compact list of its saves, and the group's throughput is measured (maintainer, 2026-12-13) | |
| scope-stays-in-bounds | FLAG | PASS | the group, its state machine, readiness, and TLS; no writer of the log | |
| failure-paths-tested | FLAG | PASS | leader stopped, peer killed, disk lost | |
| scales-without-architecture-change | FLAG | FLAG | one group orders every batch of every aggregate type; the measurement shows its limit, and the partition groups of `keep-every-partition-group-on-three-peers-and-lose-nothing-acknowledged` are the way out | `keep-every-partition-group-on-three-peers-and-lose-nothing-acknowledged` |
| events-stay-the-source-of-truth | FLAG | PASS | entries reference objects; the data stays in object storage | |
| built-as-the-gateways-own-client | FLAG | PASS | the group is infrastructure, not configuration state | |

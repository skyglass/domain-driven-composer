# Crosscutting Concepts

* **Event sourcing everywhere:** applications and the gateway itself (ADR-77) store events as the truth and state as
  a derived, rebuildable view.
* **Error codes:** every message has a code and a mitigation (ADR-48).
* **No telemetry, no secrets in the repository** (ADR-49).
* **Time:** every recorded time is the database's commit time in UTC (`recorded_at timestamptz`).
* **Naming:** ADR-23 and the `naming` skill. Generated tables are `<aggregate>_event` and `<aggregate>_<target>_link` (raw, ADR-94), and `<aggregate>_state`, `<aggregate>_pit`,
  `<aggregate>_current`, `<aggregate>_<entity>_current`, `<aggregate>_<entity>_state`, `<aggregate>_snapshot`,
  `<aggregate>_<event>` (typed views), `<aggregate>_outbox`, and `<aggregate>_idempotency`.

## Parallel writes without table locks

Many event stores serialize writers to give readers a gap-free global order: a table lock, or one advisory lock on
the whole event table. That caps write throughput at one transaction at a time. Here, writers never wait for each
other unless they change the same stream:

| Concern | Approach | Decision |
|---|---|---|
| Two saves of different aggregates | Only the row locks of their own stream; inserts spread over the index by hash key | ADR-88, ADR-104 |
| Two saves of the same aggregate | The primary key `(hash_key, version)` refuses the second; the client retries with the new version | ADR-70 |
| Readers that need commit order | Read up to the visibility horizon (the oldest running transaction), so a late commit is never skipped | ADR-104 |
| A save that spans aggregates | Prefer one aggregate per transaction with a process manager; otherwise lock in hash-key order | ADR-101, ADR-105 |
| Hot aggregates under load | Route an aggregate's commands to one node, so they queue there instead of conflicting | ADR-106 |
| One writer per aggregate | Each aggregate instance is an actor with a bounded mailbox, recovered from snapshot and events, supervised, passivated when idle | ADR-111, ADR-113 |
| Messages and timers between actors | At least once through the outbox, applied once by message ID; deadlines as events of the stream | ADR-112, ADR-114 |
| Failed events | Retry by policy, then a dead-letter channel in stream order; repeatable, idempotent decisions | ADR-115, ADR-116 |
| Repeated deliveries and resends | Processed marks in the handler's transaction; idempotency keys from every producer and for outside effects | ADR-117 |
| Nothing left behind | Reconciliation of every group against the visibility horizon; lag and dead letters as metrics; standby nodes | ADR-118 |
| Fast reads | Current tables per root and entity, history tables, typed event views, generated indexes; snapshots for rewinds | ADR-108 to ADR-110 |
| Event processing | Consumer groups split into segments claimed by nodes; each event once per group | ADR-87, ADR-103 |
| Connections and reads | Pooling per login identity; reads to caught-up subscribers | ADR-84, ADR-85 |
| A counter every save would change (such as a bank's total) | Never an aggregate: a derived table or a query | ADR-94 |

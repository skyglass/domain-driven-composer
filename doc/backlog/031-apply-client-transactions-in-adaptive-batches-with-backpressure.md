# Apply Client Transactions in Adaptive Batches with Backpressure

**Milestone:** OS-2

## Goal

Keep throughput high and steady when many clients write at once, on the ordered partitions of
`order-client-transactions-in-partitions-of-their-aggregate-roots`:

* each partition applies its transactions in joined batches whose size follows the measured throughput;
* a failed transaction leaves its batch as a dead letter, and the rest is applied again without it;
* clients are slowed down by backpressure instead of latency growing;
* partition groups move between gateway instances by a Raft membership change, never by re-hashing, without losing
  their order (ADR-197).

## Design (proposed, to be confirmed with the maintainer)

* **Adaptive batches.** A partition collects the waiting transactions of one login identity into a batch, never mixing
  logins (ADR-85). The batch size follows the measurements:
  * it grows by one while throughput rises and commit latency stays below `ddc.gateway.batching.target-latency`;
  * it halves when latency passes the target or the share of conflicts rises.

  The bounds are `ddc.gateway.batching.min-size` (1), `ddc.gateway.batching.max-size`, and
  `ddc.gateway.batching.max-wait`, the longest time a transaction waits for its batch.
* **Batching mode.** `ddc.gateway.batching.mode` is `adaptive` (default from this issue), `fixed` (always
  `ddc.gateway.batching.max-size`), or `off` (one transaction per batch, the behavior of
  `order-client-transactions-in-partitions-of-their-aggregate-roots`).
* **Joined transactions, and failed ones as dead letters (maintainer, 2026-12-07).** A batch joins its client
  transactions, in partition order, into one database transaction. Each client transaction's events, state rows, and
  outbox rows are in it (ADR-71, ADR-78). No partial state is ever committed.
  * **A failure rolls back the whole batch.** None of its client transactions is committed or answered yet.
  * **Finding the failing transaction:** from the error, when the database names the failing statement. Otherwise the
    batch is split in halves, and each half is tried again, until the failing transaction is found.
  * **Moving it to the dead-letter channel:** the failed transaction becomes a dead letter of the partition's
    dead-letter channel, as in `order-client-transactions-in-partitions-of-their-aggregate-roots`. This is recorded
    before the rest is applied again, so a crash, a takeover, or a replay excludes the same transaction.
  * **Applying again:** the rest runs as a new batch, in partition order, without the dead-lettered transaction and
    with no reordering. A later transaction that depended on it fails the same way and is decided by the same rule.
    Nothing is blocked: a dead letter never holds back its partition, its session, or its streams.
  * **A retry at the original place:** besides a retry at the end of the partition, an administrator can apply a dead
    letter at its original place by rewinding and replaying the affected streams (ADR-74,
    `correct-an-event-by-rewinding-and-replaying`). Every later event is replayed after it in order.
  * **Limits:** `ddc.gateway.batching.max-batch-retries` bounds the splitting. After that, the rest of the batch is
    applied one transaction at a time, so many bad transactions cost no more than having no batches. A run of failures
    also halves the batch size.
  * **Transient errors** (a lost connection, a serialization failure, a deadlock) retry the whole batch by the retry
    policy and exclude nothing.
  * **An expected-version conflict** is excluded from the batch the same way, and then follows
    `ddc.gateway.batching.on-version-conflict` (`refuse` by default, or `dead-letter`).
  * A replay gives the same result as without batching (ADR-99).
* **Backpressure.** Every partition's queue is bounded, and the gateway gives each session credits.
  * The product's JDBC driver waits for a credit without blocking a thread.
  * A PostgreSQL-protocol client is slowed by the gateway reading its socket later.
  * At `ddc.gateway.backpressure.timeout`, the transaction is refused with a warning code of `ddc-errors` and a
    mitigation (ADR-48), never with latency that keeps growing (ADR-86, ADR-113).
  * A busy partition slows down only the clients that write to it; other partitions keep their speed.
* **Moving partitions between instances.** The instance that owns an aggregate's command segment owns its partition
  (ADR-106, ADR-120). Adding gateway instances or client nodes moves whole partitions. A partition moves only between
  batches, and its new owner continues after the last committed transaction, so no order is lost.
* **Physical partitions** are generated from
  `order-client-transactions-in-partitions-of-their-aggregate-roots` on (`partition-by`, `partition_no`,
  `physical-partitions`). This issue adds what reads across many partitions need.
* **Results across many partitions, from the database's analytical capabilities.** Reads stay plain SQL on the parent
  tables and typed views (ADR-83, ADR-109). The database does the work across partitions, and nothing is gathered
  partition by partition in the gateway or the client:
  * **Pruning:** a query for one aggregate (by its business key, hash key, or `partition_no`) or one period (by
    `recorded_at`) reads only its partitions. The generated repositories and views add the `partition_no` predicate
    wherever the key is known.
  * **Parallel scans:** a query over many partitions, such as a bank-wide report, scans them in parallel (PostgreSQL's
    parallel append).
  * **Partition-wise work:** aggregates and joins on the partition key run per partition (PostgreSQL's
    `enable_partitionwise_aggregate` and `enable_partitionwise_join`). These are off by default in PostgreSQL, so the
    DBA setup SQL of the user guide turns them on for the application's roles (ADR-59). The gateway's readiness
    reports a role without them as a warning with a mitigation, and never changes the role itself (ADR-60).
  * **Indexes:** each time partition keeps a block-range index on `recorded_at` for time-range scans.
  * The dialect declares these capabilities (`SqlDialect`). A plugin without them keeps `partition-by: time`, and its
    queries stay correct (ADR-56).
  * Study tests on PostgreSQL 18 pin the behavior with `EXPLAIN` (ADR-79): pruning for one account, parallel append
    and partition-wise aggregation for a bank-wide sum, and partition-wise joins between an account's current table
    and its links. A surprise goes to `doc/design/database_issues.md` (`document-database-issue`).

* **Signals.** The partition metrics gain the batch size, the wait for a batch, batch retries, and refusals by
  backpressure (`constr~no-internal-telemetry~1`).
* **Decisions (ADR-141 to ADR-143, `Status: proposed`):**
  * `dsn~adaptive-batches-from-measured-throughput~1`;
  * `dsn~failed-batch-transactions-become-dead-letters~1`;
  * `dsn~credit-based-backpressure-for-client-transactions~1`.

## Resolved Questions (maintainer, 2026-12-07)

* Batches join client transactions into one database transaction. Failed transactions move to the dead-letter
  channel, and the batch is applied again without them.
* Nothing is blocked. Later transactions of a session are retried without the failed one and never refused in advance.
  When order matters, a replay applies the dead letter at its original place afterwards.
* Expected-version conflicts, physical partitions, and batching are configurable, each with a default:
  `ddc.gateway.batching.on-version-conflict` (`refuse`), `ddc.composer.event-tables.partition-by`
  (`time-and-partition` where the dialect supports it), and `ddc.gateway.batching.mode` (`adaptive`).
* The tables are physically partitioned by partition number where that is efficient for event sourcing, from OS-1
  (`order-client-transactions-in-partitions-of-their-aggregate-roots`). Queries across many partitions rely on the
  database's analytical capabilities (pruning, parallel scans, partition-wise aggregates and joins), added here.
* Partitions, their order, dead letters, and non-blocking replies come in OS-1
  (`order-client-transactions-in-partitions-of-their-aggregate-roots`); this issue adds batches, backpressure, and
  moving partitions in OS-2.

## Dependencies

* `order-client-transactions-in-partitions-of-their-aggregate-roots`
* `correct-an-event-by-rewinding-and-replaying`
* `measure-the-gateways-throughput-against-direct-connections`
* `run-several-gateway-instances-with-one-replication-leader`
* `maintain-the-time-partitions-of-event-tables`

## Demo Slice (Rewind Bank)

`absorb-a-payday-burst`: on payday, `payments-feed` deposits salaries into 10,000 accounts at once while `bank-app`
keeps serving transfers.

* The batches grow while throughput rises.
* A feed row with a broken amount fails its batch. It becomes a dead letter for an administrator, while the other
  salaries of that batch are applied in order.
* A full partition slows the feed down instead of letting transfers to other accounts wait.
* A gateway instance added during the burst takes over partitions without reordering any account.
* The benchmark of `measure-the-gateways-throughput-against-direct-connections` shows throughput and latency
  percentiles for one partition and for 64, with batching off, fixed, and adaptive.

## Acceptance Criteria

* The scenarios of `req~apply-client-transactions-in-adaptive-batches~1` and
  `req~rewind-bank.absorb-a-payday-burst~1` pass at their levels:
  * a failed transaction rolls back its batch, becomes a dead letter before the rest is applied again, and the rest
    commits in order;
  * a crash or takeover between the dead letter and the new batch excludes the same transaction;
  * a dead letter retried at its original place is applied there by a replay, with every later event after it;
  * many failing transactions in one batch end in applying one at a time, within the retry limit;
  * a transient error retries the whole batch and excludes nothing;
  * a partition keeps its order when it moves to another instance;
  * each value of `mode` behaves as documented, and its default applies without configuration;
  * a query for one account reads only its partitions, and a bank-wide report returns the same result with and
    without physical partitions;
  * a full partition slows down or refuses with a warning code and a mitigation, without slowing other partitions;
  * replay is unchanged.
* A committed benchmark report shows that partitions with adaptive batches reach a higher throughput than one
  transaction per save, and that throughput grows with the number of partitions in use, at a p99 latency no worse
  than the target.
* The benchmark also shows that a bank-wide report over physically partitioned tables, with parallel scans and
  partition-wise aggregation, is no slower than over tables partitioned by time only.
* No virtual thread pins its carrier during the benchmark.
* The three decisions are `draft`, each with `Needs` and a test traced to it.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [ ] Amend ADR-71 and the product description in `AGENTS.md`: every save stays atomic, and the saves of one partition
      may share one SQL transaction.
- [ ] Specify the requirement and its scenarios (`@pending` first), and the Rewind Bank requirement
      `absorb-a-payday-burst`.
- [ ] Promote ADR-141 to ADR-143 (added as `proposed`) to `draft` with their evidence.
- [ ] Write the failed-batch handling:
  - [ ] locating the failure, and splitting the batch in halves;
  - [ ] recording the dead letter before the rest is applied again;
  - [ ] the retry limit, with the fallback to one transaction at a time;
  - [ ] the retry at the original place by a replay.
- [ ] Write the adaptive batch controller, the batching modes, credits and backpressure, and the handover of
      partitions between instances. Add the settings, with their defaults and units, to the user guide.
- [ ] Add the block-range indexes on `recorded_at`, and the readiness check of the partition-wise settings of the
      application's roles.
- [ ] Write the study tests with `EXPLAIN` for pruning, parallel append, and partition-wise aggregates and joins, and
      the DBA setup SQL in the user guide.
- [ ] Add the batch metrics and the warning codes with their mitigations.
- [ ] Write the tests:
  - [ ] a failed batch applied again without its dead letter;
  - [ ] a crash between the dead letter and the new batch;
  - [ ] a transient error;
  - [ ] a partition moved between two instances;
  - [ ] a full partition.
- [ ] Run the benchmark and commit the report.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* req~apply-client-transactions-in-adaptive-batches~1
* req~rewind-bank.absorb-a-payday-burst~1
* dsn~adaptive-batches-from-measured-throughput~1
* dsn~failed-batch-transactions-become-dead-letters~1
* dsn~credit-based-backpressure-for-client-transactions~1

## Split Points

1. Joined batches with failed transactions as dead letters, and the adaptive batch controller, with the benchmark
   report.
2. Credits and backpressure, with the warning codes and the metrics.
3. Moving partitions between instances.
4. Queries across partitions, with their study tests and the DBA setup SQL.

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

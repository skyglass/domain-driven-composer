# GH-70 Buffer Asynchronous Writes of a Schema in the Gateway

**Milestone:** OS-1

## Goal

Let a schema use the gateway as a fast, durable buffer for many small write transactions: the gateway applies the
buffered transactions to the reference database in batches, many in one database transaction, for throughput. With
`/* sgc: async */` the client gets its answer as soon as its batch is durable in S3-compatible object storage, and
intake never opens a PostgreSQL connection; a synchronous transaction keeps the database's own answer and is never
combined with another (ADR-149, ADR-180) (maintainer, 2026-12-09: "confirm all", after the reference project). Every other statement passes through
with the database's own answer. Added on 2026-12-07 (maintainer: "include asynchronous sql queries and bufferization
... I changed my mind"), after the reference setup the maintainer named.

## Design (proposed, to be confirmed with the maintainer)

* **Any schema, registered internally (ADR-149, ADR-173, maintainer, 2026-12-14):** no statement declares a buffered
  schema. Any schema the client may write, outside a replicable one, takes asynchronous writes; the first asynchronous
  transaction on it checks that the schema exists and that the DBA granted the apply login the writes on its tables,
  registers it with its write log in `sgc_gateway_schema` (mode `BUFFERED`, no new statement), and goes on. A missing
  schema and a missing grant of the apply login get one refusal, like a missing privilege (`42501`, `E-SGC-98`, the
  mitigation names both of the DBA's steps), so a client cannot tell whether the schema exists, and nothing is
  buffered. A replicable schema's asynchronous writes go to its
  transaction log, never to the buffer. Every other schema keeps every guarantee.
* **Per transaction:** on a buffered schema, the client chooses with the first write of a transaction:
  `/* sgc: async */` or `/* sgc: sync */`; without a marker the transaction is synchronous (a schema has no default
  write mode), a later write with the other
  choice is refused, and in autocommit each statement is its own transaction. Without the gateway the marker is a
  comment. A driver that strips comments uses the session setting `SET sgc.write_mode = 'async'` instead.
* **Synchronous, never combined (ADR-180):** a synchronous transaction runs in the client's own session with the
  database's own answer, as on any other schema; a synchronous statement after asynchronous ones of the same session
  waits for their apply first.
* **Durable in object storage before the answer (ADR-149, G2 of the gap review, 2026-12-14):** asynchronous
  transactions are gathered for at most `sgc.gateway.buffer.flush-interval` (2 ms) or `sgc.gateway.buffer.flush-size`
  (1 MiB) and written in the format GH-54 measured (`doc/experiments/transaction-logs.md`): each instance uploads its
  batch as one immutable object `intake/<instance-id>/<raft-term>/<sequence>` with a conditional create, through the
  storage port, and commits the batch's metadata in the instance group, which gives the transactions their positions
  in the schema's log in commit order; a compactor writes one object per log `logs/<log-id>/<first-position>` with a
  checksum chained to the previous one (ADR-80). No instance races another for a position. Each transaction carries
  the client's idempotency key (ADR-117). Each client gets its `CommandComplete` and a notice
  with a warning code and the transaction's ID once its chunk is written. A resend with the same key is answered with
  the first answer, never written twice. Intake opens no connection to PostgreSQL.
* **The write log's metadata and its setup (maintainer, 2026-12-14: "confirm all"):** as the reference project's
  journal does, a batch's metadata names each transaction's ID, schema, and idempotency key, so that the group's state
  machine gives the positions and answers a resend with the first transaction's ID; a batch is written early before its
  metadata outgrows the group's 64 KiB entry. The modules reach the instance group through the shared ports
  `InstanceGroupEntries` and `InstanceGroupEntryApplier` in the gateway's root package, which the operations module
  implements. A gateway without the instance group or object storage refuses asynchronous writes with `E-SGC-107`;
  `sgc.gateway.object-storage.directory` gives one instance and the acceptance tests a directory as the bucket.
* **Applied in order, in batches, by the apply login (G1):** a leader-only applier
  (`run-scheduled-jobs-on-the-leader-only`) reads the log in order and applies many transactions in one database
  transaction, with the applied position in the same transaction, on a small pool of apply sessions (ADR-180). It logs
  in with the gateway's own apply login, which the DBA grants the writes of its buffered schemas only and which acts for
  no one: no `SET ROLE`, no membership in a client's role (ADR-145, as in the reference project).
* **A failing transaction is isolated by a savepoint (G4):** each transaction of a batch runs in a `SAVEPOINT` of its
  own; one that fails, also one PostgreSQL refuses after its acknowledgement, is rolled back to its savepoint and kept
  as a dead letter with its error, and the rest of the batch is applied and committed; a transient error (connection,
  serialization) retries the whole batch and dead-letters nothing. The client sees a dead letter as a notice on its
  next statement of the session, and in the audit and the metrics. The cost of the savepoints is measured with the
  apply throughput.
* **The session's state at intake (G6):** each transaction carries the `search_path` of its session at intake, and the
  applier sets it with `SET LOCAL search_path` before the transaction, so an unqualified name means at apply what it
  meant at intake. Time functions such as `now()` give the time of the apply; the user guide says so, and that a
  client that needs the time of its write sends it as a value.
* **A bounded backlog (G5):** a buffered schema's transactions that are committed in the log and not yet applied are
  bounded by `sgc.gateway.buffer.max-backlog`; past it, a new asynchronous transaction is refused at once with a
  retryable error code and a mitigation, and the backlog is a metric.
* **A resend is applied once (G7):** the applier keeps the idempotency keys it applied and skips a resend; ordering and
  fencing of producers are `order-buffered-writes-with-producer-sessions-and-deadlines`. The key comes with the marker,
  `/* sgc: async key='pay-4711' */`, or from `SET LOCAL sgc.idempotency_key` inside the transaction; a transaction
  without a key is not deduplicated (ADR-150, maintainer, 2026-12-14).
* **The answer (maintainer, 2026-12-14):** an asynchronous write reports 0 rows in its command tag (`INSERT 0 0`,
  `UPDATE 0`) and a notice with a warning code and the transaction's ID, because its rows are known only at apply; the
  user guide says that a client that checks row counts, such as an ORM's optimistic locking, writes synchronously.
* **Read your writes and a synchronous statement after asynchronous ones** are
  `read-your-asynchronous-writes-in-the-same-session` (G3).
* **Limits:** only `INSERT`, `UPDATE`, `DELETE`, and `MERGE` with literals or parameters are buffered, at most
  `sgc.gateway.buffer.max-transaction-size` (1 MiB) per transaction; anything else on the async path is refused with an
  error code that names the synchronous path, and on the synchronous path runs directly in the client's session. Bulk loads stay with `COPY`, synchronously.
* **Not the source of truth:** a buffered schema's tables stay the database's own; other database users may read and
  write them directly. A buffered schema is not a replicable schema; applied chunks are removed from object storage
  after `sgc.gateway.buffer.retention` (7 days).
* **The grant snapshot (ADR-146)** is `decide-asynchronous-writes-by-grant-snapshots` (G3); until it is merged, an
  asynchronous write the client's role may not make is answered, fails at apply with the apply login's grants or is
  written with them, and the user guide says that a buffered schema's asynchronous writes are not yet checked against
  the client's grants; without a marker every write stays synchronous.
* **Checked at intake:** an asynchronous write is checked against the cached structures before its answer
  (`check-buffered-writes-against-cached-structures-at-intake`, `infer-types-and-cache-the-analysis-at-intake`), so a
  statement PostgreSQL would certainly refuse is refused at once instead of becoming a dead letter.
* **No views in OS-1:** an asynchronous write that reads a view is refused with an error code that names the
  synchronous path: a view reads with its owner's rights unless it is `security_invoker`, which the grant snapshot
  cannot answer for (`support-views-in-asynchronous-writes`, OS-2).
* **Signals:** buffer depth, the age of the oldest unapplied transaction, apply latency, and dead letters, per schema
  and partition, to the customer's own monitoring.
* **Decisions (ADR-149, ADR-150, ADR-180, `draft`):** `dsn~buffered-asynchronous-writes~1`, `dsn~write-mode-chosen-per-transaction~1`, `dsn~synchronous-transaction-applied-alone~1`.
* Long asynchronous reads are `run-long-reads-asynchronously-and-fetch-their-results-later`.
* **Phase 1 of the build order** (maintainer, 2026-12-09): no dependency on `order-client-transactions-in-partitions-of-their-aggregate-roots`, `retry-failed-events-and-route-them-to-dead-letter-channels`, `keep-the-gateways-configuration-as-events-in-a-configuration-database`, which come with event sourcing in phase 3; one sequence per schema; a write that fails is kept with its error for the client to see and to submit again; the applied position and the failed writes live in plain SQL tables, written once per apply batch, never per
  client transaction.

* **Modules (maintainer, 2026-12-14):** intake in `writeintake`; the batched apply in a new Spring Modulith module
  `logapply` for the log apply context, which speaks to the other modules only through shared ports.

* **The batched apply, after the reference project's batched apply (maintainer, 2026-12-14, ADR-210):**
  * *Probe first:* before the applier, a probe IT on PostgreSQL with pgjdbc records what a failed statement, a failed
    JDBC batch (its update counts), and a conflict (`40001`, `40P01`) do inside a transaction with savepoints; it stays
    as an asserting regression IT that names ADR-210, and a difference from the documentation goes to
    `doc/design/postgresql_database_issues.md`.
  * *The failing statement names its transaction:* no bisection; a data error rolls back to the member's savepoint.
  * *A conflict costs only its transaction and the ones after it:* the ones before commit, the next run starts at it,
    and the conflict is counted in `sgc.buffer.apply.conflicts`; a failed commit or a lost connection retries the
    whole batch (this refines G4).
  * *Fence once per commit:* a batch checks the leader's term and moves the applied position once, in its commit.
  * *Woken by a commit (ADR-211):* the instance group signals each committed position of a schema's log in memory to
    the leader's applier; the signal is lossy and coalescing, the apply period stays the fallback, and after a conflict
    or for a halted schema only the period wakes it.
  * *Limits and statistics:* `sgc.gateway.buffer.apply.max-transactions` (100), `max-statements` (1,000), and
    `max-bytes` (8 MiB); each batch is measured in `sgc.buffer.apply.batch.*`, tagged by schema and outcome in lower
    case, and recorded per committed batch in the apply schema's plain table `apply_batch` until phase 3; they refuse
    nothing.
  * *Intake writes nothing per client transaction (ADR-149):* proved twice, by an architecture test (the asynchronous
    write path reaches no JDBC, no Spring transaction, and no configuration-database adapter) and by a `Slow`
    component IT that counts the database's commits by the top-level transaction ID each row records
    (`txid_current()`): 1,000 asynchronous INSERTs give 0 commits at intake and 10 at the apply.

## Contract (derived before code)

**Intake, `asynchronous-write-acceptor`:**

* *Precondition:* a client session on a schema that is not replicable; the transaction's first write chose `async`,
  or the session did with `SET LOCAL sgc.write_mode`.
* *Postcondition:* either the transaction is in the schema's write log, committed in the instance group, and the
  client got `INSERT 0 0` and `W-SGC-96` with its ID; or it was refused with an error code and nothing of it is in the
  log. A resend with an applied or logged key gets the first answer and adds nothing.
* *Registration:* the first asynchronous transaction on a schema checks it once through the catalog login (it exists,
  the apply login may write its tables) and registers it; the registration is idempotent, so two instances that
  register it at once leave one row; a refusal registers nothing.
* *Invariants:* intake opens no client connection to PostgreSQL for an asynchronous transaction; one transaction has one write
  mode; a logged transaction carries its writes, parameters, key, and the session's `search_path`.
* *Interruption:* (1) before the upload: nothing is logged, the client gets an error and may resend; (2) after the
  upload, before the commit in the instance group: an orphan object no commit refers to, removed by the retention;
  the client gets an error and resends, and its key keeps the resend single; (3) after the commit, before the answer:
  the transaction is logged and will be applied; the client resends with its key and gets the first answer.

**Apply, `buffered-batch-applier`:**

* *Precondition:* this instance is the leader; the schema's apply position in the reference database is `p`.
* *Postcondition:* the transactions after `p` up to the batch's end are each applied or a dead letter, and the
  position is the batch's end, in one PostgreSQL transaction; or nothing changed and the batch is retried.
* *Invariants:* log order; each transaction once (position and applied keys commit with the work); a data error
  affects only its own transaction (savepoint); a transient error dead-letters nothing; the apply login acts for no one.
* *Transitions:* `logged` -> `applied` | `dead letter`; a dead letter stays one until a later issue retries it.
* *Interruption:* (1) before the commit: PostgreSQL rolls back, the position stays `p`, and the next leader applies
  the same batch again; (2) after the commit, before the leader notes it: the position in the reference database is
  the truth, and the next run starts after it; (3) a former leader that still runs is fenced by its term
  (`LeaderTermFence`, ADR-196) before it commits.

## Dependencies

* `declare-gateway-schemas-with-sql`
* `keep-objects-in-s3-compatible-storage-behind-one-port`
* `pass-postgresql-statements-through-with-the-clients-own-login`
* `declare-each-schemas-configuration-and-route-statements-by-it`
* `check-buffered-writes-against-cached-structures-at-intake`
* `infer-types-and-cache-the-analysis-at-intake`
* `authorize-clients-with-keycloak-roles-and-postgresql-grants`
* `probe-transaction-logs-in-object-storage` (GH-54, the log format)
* `run-one-raft-group-over-the-gateways-instances` (the commit of a batch's metadata)

## Demo Slice (Rewind Bank)

`payments-feed` writes its card authorizations into the buffered schema `card_feed` asynchronously; Ben's report reads
them after the apply, and a row with a broken amount becomes a dead letter for Ada while later rows are applied.

## Acceptance Criteria

* The scenarios of `req~write-asynchronously-into-a-buffered-schema~1` pass at their levels: the answer comes after
  the batch is committed in the log and before the apply; a resend with the same idempotency key is applied once; the
  order of the log holds at apply; a failed transaction becomes a dead letter, rolled back to its savepoint, while the
  rest of its batch is applied; a statement outside the forms or the size limit is refused with a mitigation; a
  synchronous transaction on the same schema gets the database's own answer in a transaction of its own.
* Intake of an asynchronous transaction opens no PostgreSQL connection, and the reference sees one commit per apply
  batch, not per client transaction (counted in a test); the applier writes with the apply login and no `SET ROLE`.
* Two instances writing the same schema's log concurrently lose no transaction and duplicate none, in GH-54's format.
* An unqualified table name is applied to the table the session's `search_path` named at intake, not the apply login's.
* The probe IT of PostgreSQL's failed statements, failed JDBC batches, and conflicts with savepoints passes as a
  regression test naming ADR-210; a conflict at a later member commits the ones before it, and each batch's
  statistics are recorded and measured.
* The architecture test of the asynchronous write path and the `Slow` commit-counting component IT prove that intake
  commits nothing per client transaction and the database sees one commit per apply batch.
* A backlog past `sgc.gateway.buffer.max-backlog` refuses a new asynchronous transaction with a retryable error code,
  and the backlog is a metric.
* (`Slow`) The answer latency of asynchronous writes on SeaweedFS and the apply throughput with and without savepoints,
  recorded in `doc/experiments/`, with the flush settings' defaults confirmed or changed by it.
* The first asynchronous write on a schema that does not exist, or whose tables the apply login may not write, is
  refused with `42501` and `E-SGC-98`, the same refusal for both, and registers nothing; otherwise the schema is registered once, also when two instances register it at the same time, and the write is
  buffered. An asynchronous write on a replicable schema is never buffered.
* An asynchronous write that reads a view, or names a table, column, or function PostgreSQL would refuse, is refused
  at intake with an error code and a mitigation, and nothing is buffered.
* A bound parameter value of a buffered write is checked like a literal of the same column
  (`infer-types-and-cache-the-analysis-at-intake`, G4): a value PostgreSQL's input function certainly refuses in every
  session is refused at intake with its SQLSTATE, and nothing is buffered.
* A crash after the answer and before the apply loses nothing: the restarted gateway applies the transaction once.
* Two installations that share a bucket never touch each other's write log: each keeps its keys under
  `sgc.gateway.object-storage.prefix` and claims the prefix first; on a prefix another installation claimed,
  asynchronous writes are refused (`E-SGC-116`) and the retention removes nothing (maintainer, 2026-12-16).
* ADR-149, ADR-150, and ADR-180 are `draft`, each with `Needs` and a test traced to it.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Run the applier's DDL with a `lock_timeout` and retry it, so that an open client result never stops the log (ADR-187).
- [x] Specify the requirement and its scenarios (`@pending` first); promote ADR-149, ADR-150, and ADR-180 to `draft` with their evidence.
- [x] Write the schema's write log of chunks, its internal registration at the first asynchronous write, and the marker and session setting.
- [x] Write the batch apply in log order with a savepoint per transaction, the dead letters, the `search_path` per
  transaction, and the bounded backlog.
- [x] Add the settings, the warning and error codes, and the metrics; document them in the user guide.
- [x] Write the tests, including a redelivery, a resend, and a crash between the answer and the apply.
- [x] Run the product discovery review before committing a visible change.
- [x] Keep the write log under the installation's prefix and claim it before any call, so two installations sharing a
  bucket never remove each other's uploads (after the reference project's foreign-storage check).
- [x] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* req~write-asynchronously-into-a-buffered-schema~1
* dsn~buffered-asynchronous-writes~1
* dsn~write-mode-chosen-per-transaction~1
* dsn~synchronous-transaction-applied-alone~1
* dsn~batched-apply-isolates-a-failing-transaction~1

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The scenarios of `req~write-asynchronously-into-a-buffered-schema~1` pass at their levels: answer after the log's commit and before the apply, a resend applied once, log order at apply, a dead letter rolled back to its savepoint with the rest of its batch applied, a refusal with a mitigation, a synchronous transaction with the database's own answer | `GatewayCucumberIT` 142 scenarios green, among them `answers-once-the-batch-is-committed~1`, `applies-a-resend-once~1`, `takes-the-key-of-set-local~1`, `applies-many-transactions-in-one-commit~1` (log order), `dead-letters-a-failing-transaction~1` (with the `W-SGC-97` notice), `refuses-what-it-cannot-take-asynchronously~1`, `refuses-a-mixed-transaction~1`, `answers-a-synchronous-write-as-postgresql~1`; the crash and two-instance scenarios stay `@pending` at Cucumber and are proved by `BufferedWritesApplyOnceIT` | Verified |
| Intake opens no PostgreSQL connection; one commit per apply batch, counted in a test; the apply login without `SET ROLE` | `AsynchronousWritePathArchitectureTest` (the write path reaches no JDBC, Spring transaction, or configuration-database adapter, even transitively, and a negative test); `BufferedWritesApplyOnceIT.aThousandAsynchronousWritesCommitNothingAtIntakeAndOncePerBatchAtTheApply` (`Slow`: 0 commits before the apply, 10 after it); scenario `applies-with-its-own-login~1` (acting role and session login both the apply login) | Verified |
| Two instances writing one schema's log at once lose and duplicate nothing | `ObjectStorageBufferedWriteLogTest.twoInstancesWritingTheSameSchemasLogLoseNoTransactionAndDuplicateNone`; `BufferedWritesApplyOnceIT.twoInstancesWritingOneSchemasLogAtOnceGetEveryTransactionAppliedOnce` (`Slow`, three Raft peers, 201 transactions with a resend, applied once on PostgreSQL) | Verified |
| An unqualified table name is applied to the table of the session's `search_path` at intake | scenario `keeps-the-sessions-search-path~1`; `PostgresqlLogApplierIT.appliesABatchInOneCommitWithTypedParametersAndTheSessionsSearchPath` | Verified |
| The probe IT of failed statements, failed JDBC batches, and conflicts with savepoints names ADR-210; a later conflict commits the members before it; each batch's statistics are recorded and measured | `BatchApplyProbeIT` (3); `PostgresqlLogApplierIT.aDeadlockCommitsTheMembersBeforeItAndTheNextRunStartsThere` and `aRowLockAClientHoldsStopsTheBatchAsAConflictInsteadOfTheLog`; `apply_batch` row asserted in `keepsAFailingTransactionAsADeadLetterAndAppliesTheRestOfItsBatch`; `MicrometerApplyMetricsTest` | Verified |
| The architecture test and the `Slow` commit-counting component IT prove no commit per client transaction at intake | `AsynchronousWritePathArchitectureTest` (2); the commit-counting test of `BufferedWritesApplyOnceIT` counts the database's commits by the top-level transaction ID each row records | Verified |
| A backlog past `sgc.gateway.buffer.max-backlog` is refused retryably and is a metric | scenario `refuses-past-the-backlog-limit~1` (`53400`, `E-SGC-95`); `AsynchronousWriteAcceptorUseCaseTest.aNewTransactionIsRefusedRetryablyWhileItsSchemasBacklogIsFull`; gauge `sgc.buffer.backlog` | Verified |
| (`Slow`) Answer latency on SeaweedFS and apply throughput with and without savepoints in `doc/experiments/`, flush defaults confirmed | `BufferedWritesBenchmarkIT` (`Benchmark`), `doc/experiments/buffered-asynchronous-writes.md`: p50 9.4 ms and p99 16.3 ms after each writer's first at the 2 ms default; savepoints cost a factor of 2.6 in plain JDBC; `flush-interval` 2 ms and `flush-size` 1 MB stay; the first write of a newly opened log waits 0.3 to 0.9 s, recorded as an open observation | Verified |
| A missing schema and a missing grant get the same `42501`/`E-SGC-98` refusal and register nothing; registration once, also by two instances at once; a replicable schema is never buffered | scenarios `registers-the-schema-at-its-first-asynchronous-write~1` and `refuses-a-schema-it-cannot-buffer~1` (both cases); `CatalogBufferableSchemasTest`; `JdbcSchemaConfigurationsIT` (two instances, 20 schemas, each registered once with one audit entry); the router's domain scenarios route a write on a replicable schema to `REPLICATE` | Verified |
| A write reading a view or naming what PostgreSQL would refuse is refused at intake, nothing buffered | scenario outline `refuses-what-it-cannot-take-asynchronously~1` with `nothing was buffered`; `WriteIntakeChecksTest` | Verified |
| A bound parameter value is checked like a literal | scenario `checks-a-bound-parameter-like-a-literal~1` (`22P02`, `E-SGC-92`, nothing buffered) | Verified |
| A crash after the answer loses nothing; applied once after the restart | `BufferedWritesApplyOnceIT.aWriteAnsweredBeforeACrashIsAppliedOnceAfterTheRestart` (`Slow`) | Verified |
| Two installations sharing a bucket never touch each other's write log | scenario `refuses-on-a-prefix-another-installation-claimed~1` (`58000`, `E-SGC-105` naming `E-SGC-116`, nothing buffered); `ClaimedObjectStorageTest` (keys under the prefix, every call refused on another installation's prefix, the retention removes nothing there, the first committed installation wins and survives a snapshot, `E-SGC-117` while the group has not agreed) | Verified |
| ADR-149, ADR-150, and ADR-180 are `draft` with `Needs` and a traced test | ADR-149 `Needs: impl, utest, itest`, ADR-150 `Needs: impl, utest`, ADR-180 `Needs: impl, utest, itest`; the trace is green | Verified |
| The demo slice's documents exist and are traced | `req~rewind-bank.feed-card-authorizations-asynchronously~1` with three scenarios (`@pending` until the demo application has its `payments-feed` client, like every demo requirement), in `feature.md` and the README's story; the trace is green | Verified |

Checks (2026-12-16): `scripts/local-ci.sh --affected` passed but for a readiness test that fails under load, which passed
alone; the targeted recheck after it, 143 Cucumber scenarios, the trace, `PostgresqlLogApplierIT` (7) and
`GatewayApplicationIT` (6), the coverage gate (93.3% of 74 changed classes), and Grype (no vulnerabilities) passed. Sonar:
ADR-54's ratchet at its baseline (debt ratio 0.0), the server's quality gate OK, and no finding in this pull request's
code; S2077 in `PostgresqlLogApplier` is reviewed as safe (`thrt~the-appliers-sql-is-injected~1`), and three findings
older than it remain. Two tests that fail under load, the readiness test and the Raft rejoin test, go to
`steady-the-readiness-and-raft-rejoin-tests`.

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, `doc/design/open_issues.md` (none), this changeset, `014.7.2`, GH-66 and GH-68,
ADR-145, ADR-146, ADR-149, ADR-180, `doc/experiments/transaction-logs.md` (GH-54), the `ObjectStorage` port, the
reference project's plans of the buffered schema, the grant snapshot, and the batched apply (2026-12-14).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion names its scenario, test, or decision | |
| trace-targets-exist | REQUIRED | PASS | the requirement is written by this issue; the decisions exist as proposed | |
| dependencies-done | REQUIRED | PASS | every dependency is merged, the last GH-68 | |
| open-questions-resolved | REQUIRED | PASS | G1 the apply login acts for no one; G2 GH-54's format (maintainer, 2026-12-14: "confirm all") | |
| scope-stays-in-bounds | FLAG | PASS | read-your-writes and the grant snapshot moved to `014.7.3` and `014.7.4` (G3); producer ordering stays in `014.7.2` (G7) | |
| failure-paths-tested | FLAG | PASS | a savepoint per transaction (G4), a bounded backlog (G5), the session's `search_path` (G6), a crash, a resend | |
| scales-without-architecture-change | FLAG | PASS | intake on every instance, the applier on the leader (ADR-196) | |
| events-stay-the-source-of-truth | FLAG | PASS | phase 1: plain tables for the applied position and the failed writes | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1; `GrantSnapshot` as events by ADR-146 | |

Product review: ASK, answered - the apply login acts for no one, so until `decide-asynchronous-writes-by-grant-snapshots`
the asynchronous mode stays off by default and the user guide says that its writes are not checked against the
client's grants.

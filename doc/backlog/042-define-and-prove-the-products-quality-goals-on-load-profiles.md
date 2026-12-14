# Define and Prove the Product's Quality Goals on Load Profiles

**Milestone:** OS-2 (after OS-1, maintainer, 2026-12-10)

## Goal

A client of the gateway gets at least the quality goals it would get from Kafka, PostgreSQL, and S3 object storage, and
more. These tools are yardsticks, not components (maintainer, 2026-12-10: "I as a client want to have the same quality
goals as for these tools and even more"). Each goal is a measured target on a named load profile. Repeated, gated runs
prove it, and the same meters show it in the operator's own monitoring. That replaces today's one-off benchmark numbers
with reliable ones (maintainer, 2026-12-10: "I want to have more reliable metrics").

The goals are split in two (maintainer, 2026-12-10):

* **Business quality goals** are `req~` items with acceptance scenarios and Cucumber tests;
* **technical quality goals** are `constr~` items with `impl` and `utest` or `itest`.

## Design (proposed, to be confirmed with the maintainer)

* **A third requirement group, `quality`** (maintainer, 2026-12-10): `doc/design/domain/requirements/quality/<req>/`
  beside `global` and `security`, each requirement with its `<use-case>/scenarios.feature`. It is listed under a new
  `## Quality Requirements` in `doc/system_requirements.md`. `SpecificationLayoutTest` and ADR-9 allow the group, and a
  quality requirement covers `feat~domain-driven-composer~1`. The table in `doc/design/quality_requirements.md`
  refers to these items.
* **Yardsticks.** Each goal names the guarantee of the tool it matches, and what the product adds:

  | Yardstick | Guarantee a client knows | The product's goal |
  |---|---|---|
  | Kafka | order per partition, millions of records per second per cluster, latency of a few milliseconds, consumer lag as a measure of freshness, `acks=all` durability | order per aggregate partition; bulk rows per second at Kafka's scale per load profile; subscriber freshness measured like consumer lag; no acknowledged commit lost |
  | PostgreSQL | ACID transactions, no lost commit with synchronous commit, streaming of large results | the same through the gateway, with a bounded overhead compared with a direct connection, and large results streamed with flat memory |
  | S3 | 99.999999999% durability and 99.99% availability of stored objects | the transaction log in object storage keeps S3's durability; the gateway's own availability objective is at least 99.99% of valid requests |
  | more | — | scale-out close to linear with instances; overload slows clients by credits (ADR-143) instead of growing latency; deliberate refusals never use up the error budget |

* **Business quality goals (`req~`, one group each, `Status: proposed`):**
  1. `bulk-ingestion-of-millions-of-rows`: a client application loads millions of rows (Rewind Bank transfers) in
     batches within a short target time;
  2. `streamed-reads-of-large-results`: a result of tens of millions of rows is fetched in chunks, and the gateway's
     memory stays flat;
  3. `statement-and-commit-latency-objectives`: p50, p99, and p99.9 of the overhead compared with a direct connection,
     and of the commit acknowledgement, at nominal load;
  4. `throughput-objectives`: rows per second, transactions per second, and batch rows per second per load profile;
  5. `availability-objective-with-an-error-budget`: the share of valid requests answered; deliberate outcomes (session
     limit 53300, drain, E-DDC-57, credits) are counted apart and use no error budget;
  6. `no-acknowledged-commit-is-lost`: durability of every acknowledged commit and of the transaction log in object
     storage;
  7. `failover-recovery-objectives`: recovery time and recovery point when an instance or the database fails over;
  8. `replication-freshness-objective`: how far a subscriber is behind, measured like consumer lag;
  9. `order-within-an-aggregate-partition`: transactions of one aggregate root are applied in the order they arrived,
     under load, delays, and resends;
  10. `scale-out-throughput`: throughput grows close to linearly from 1 to 4 instances;
  11. `bounded-behaviour-under-overload`: above capacity, clients are slowed down and latency stays bounded;
  12. `buffered-writes-are-answered-fast-and-kept`: a buffered schema (ADR-149) answers an asynchronous write within
      its flush interval plus one object write at p99, and loses no answered write (yardstick: Kafka's producer batching
      with `linger.ms` and `acks=all`);
  13. `buffered-data-is-read-consistently`: a client reads its own buffered writes, and every reader sees buffered
      data in log order, the same before and after the buffer is applied to the database;
  14. `buffers-grow-and-run-in-parallel-with-the-load`: buffers of any size, filled and flushed in parallel per
      schema and partition, keep throughput rising with the load until their configured memory or credit bound, then
      slow clients down (ADR-143) instead of failing or growing latency;
  15. `transaction-log-durability-and-integrity`: every committed log transaction survives instance, database, and
      storage failures with S3's durability; positions are gap-free and in commit order; the chained checksum detects
      any changed, lost, or reordered entry (ADR-80, ADR-156, ADR-160);
  16. `transaction-log-throughput-and-replay`: appends per second, catch-up and replay speed of a subscriber, and
      the time to rebuild a state from the log, per load profile (yardstick: Kafka's consumer catch-up);
  17. `transaction-log-retention-and-recovery`: retention, compaction, and snapshots keep the log's size bounded
      without losing what replay and time travel need; recovery after a crash resumes at the last durable position
      with no duplicate effect (ADR-115 to ADR-118);
  18. `connections-serve-many-sessions`: many client sessions share few database connections (`014`, `018.4`) with
      bounded pool waits at p99, and a connection lost under load is replaced without failing a committed
      transaction.
* **Technical quality goals (`constr~` in `doc/design/constraints.md`, `Status: proposed`, `Needs: dsn`; the
  enforcing ADRs need `impl` and `utest` or `itest`):**
  1. `batching-configuration-is-bounded-and-documented`: batch sizes and the target latency (ADR-141) are checked at
     startup, with documented defaults;
  2. `partitions-keep-order-and-stay-even`: the partition of an aggregate root is stable, and the hash skew stays
     within a bound (ADR-140, `014.5`);
  3. `database-settings-the-goals-depend-on`: the session limits, `synchronous_commit`, the statement timeout, and the
     chunk size are checked and reported (`018.3`);
  4. `object-storage-writes-per-batch`: one object per batch, never one per transaction; retries carry an idempotency
     key; multipart above a threshold (`009.8`);
  5. `every-objective-has-a-meter`: a Micrometer histogram with the objective's buckets and an `outcome` tag, the same
     in tests and in production, with no telemetry (`constr~no-internal-telemetry~1`);
  6. `benchmarks-are-repeatable-and-gated`: warm-up, repeated runs, the median with its spread, a baseline file in
     `doc/design/quality/`, and a regression gate in the Benchmark run, like the Sonar baseline (ADR-54);
  7. `memory-per-session-is-bounded`: waiting messages, message size, and result chunks have upper bounds (E-DDC-53,
     E-DDC-57);
  8. `connection-configuration-is-bounded-and-documented`: the pool sizes, connection and login timeouts, idle and
     maximum lifetimes, and reconnect backoff are checked at startup and documented with their defaults;
  9. `buffers-are-dynamic-parallel-and-bounded`: the buffer's flush interval, flush size, number of parallel buffers
     (per schema and partition), and total memory are configured, can change at runtime without a restart, and never
     exceed their memory bound; a full buffer applies backpressure;
  10. `the-transaction-log-is-written-and-checked-the-same-way-everywhere`: one writer and one checksum per log format
      (ADR-156), conditional creates for gap-free positions, idempotency keys on every append, and a verifier that runs
      on every read.
* **Load profiles** in `doc/design/quality/load-profiles.md`: `development` (one instance, Testcontainers),
  `reference` (the Traefik deployment, two instances), and `production-like` (four instances, managed PostgreSQL,
  object storage). Each records its hardware, data volume, clients, and the targets that apply.
* **Targets** (maintainer, 2026-12-10: "calibrate, then fix"): the issue starts from provisional targets, for example
  1,000,000 rows in at most 60 s, a p99 overhead of at most 2 ms, a p99 commit acknowledgement of at most 50 ms,
  99.99% availability, a failover of at most 30 s with no lost commit, a subscriber lag of at most 1 s at p99, and at
  least 0.8 times linear scale-out, a buffered write answered within its flush interval plus 100 ms at p99, and
  a subscriber that catches up at least 10 times faster than the log grows. The first repeated runs per load profile calibrate them, and the baseline file
  then fixes them; a later change to a target needs the maintainer.
* **Tests:** the acceptance tests of the business goals are tagged `Benchmark` (with `Slow` where they start their own
  containers) and run in the daily build on the `reference` profile. Each also has a fast variant on the `development`
  profile, with scaled-down volumes and the same assertions on the meters, which runs in the scoped check.
* **Security:** `doc/design/security/threat_model.md` (overload and resource exhaustion, which the overload goal and
  the bounded memory per session mitigate), `impacts_external_interfaces_apis.md` (new meters and settings), and
  `constr~no-internal-telemetry~1` (the meters stay in the operator's monitoring). No new threat is expected; the
  assessment confirms it.
* **Stored elements:** none until phase 3. The baseline and load profiles are files; the meters hold no state.

## Quality Goal Review

Quality goal review: NOT REACHABLE (2026-12-10, against the ADRs and code of 2026-12-10, before any measurement;
`question-the-architecture-against-the-quality-goals`). Every estimate below is one of these: a vendor's documented
limit (doc), a calculation from such a limit (est), or an assumption (asm). No load profile has been measured yet.

| Goal | Load profile and target | Bottleneck | Estimate and source | Verdict | Alternative (effect, cost, owner) |
|---|---|---|---|---|---|
| 1 bulk ingestion | reference: 1,000,000 rows in at most 60 s (16,700 rows/s) | one session's serial executor, plus JSON per row on WebSocket messages of at most 1 MiB | PostgreSQL batch inserts reach tens of thousands of rows/s on one connection (asm); JSON encoding and decoding is not measured | at risk | batch messages with a binary or columnar row encoding (fewer bytes, protocol v2, 013.1.1); `COPY` in the provider for batches (much faster, new SPI method, 031) |
| 2 streamed reads | reference: 10,000,000 rows, flat memory | the PostgreSQL driver keeps the whole result in memory in autocommit mode, whatever the fetch size (doc: the driver uses a cursor only when autocommit is off) | memory grows with the result, so 10,000,000 rows means gigabytes (est) | not reachable | read large results in an implicit read-only transaction with a cursor (memory flat, small change to `JdbcProviderSession`, 013.1.1); asynchronous reads with kept results (ADR-144) |
| 3 latency | reference: p99 overhead of at most 2 ms; p99 commit acknowledgement of at most 50 ms | Traefik and TLS hops, JSON, and the commit itself | the gateway's overhead is not measured on WebSocket (Jetty was measured only relative to Tomcat); a synchronous PostgreSQL commit takes a few ms (asm); a buffered commit waits for an object write | at risk; for buffered commits see goal 12 | measure first (024); keep Traefik in TCP passthrough |
| 4 throughput | production-like: rows/s at Kafka's scale (millions per cluster) | the leader-only applier of ADR-149, one database transaction stream per schema | one apply connection carries tens of thousands of rows/s (asm), so it is orders of magnitude short of millions | not reachable for apply; intake can reach it (stateless, answered at the object write) | apply partitions in parallel on apply sessions (ADR-180) where their tables do not conflict (large effect; ordering proof needed; ADR change of ADR-149); `COPY` on apply |
| 5 availability | production-like: 99.99% of valid requests | synchronous writes depend in series on PostgreSQL, Keycloak, Traefik, and object storage | the product of the parts falls below 99.99% (est): S3 Standard is designed for 99.99% availability, with an SLA of 99.9% (doc), and a managed PostgreSQL has its own SLA | at risk | buffered writes keep accepting while PostgreSQL is down (already ADR-149); one objective per write mode; redundant Keycloak (cost) |
| 6 durability | all: no acknowledged commit lost | PostgreSQL's `synchronous_commit` and standby mode for synchronous writes; for a replicable (captured) schema, an asynchronous standby can lose a commit at failover | buffered writes are answered after the object write, at S3's 99.999999999% (doc); synchronous writes depend on the database's settings | at risk (synchronous), reachable (buffered) | check and report `synchronous_commit` and the standby mode (constraint 3, 018.3); require a synchronous standby on the production-like profile |
| 7 failover | production-like: at most 30 s, RPO 0 | the managed database's failover | a Multi-AZ instance fails over in about 60 to 120 s (doc); a cluster with readers is faster (doc) | not reachable on a single Multi-AZ instance | an RTO per write mode: buffered writes ride through a database failover; a database cluster profile (cost) |
| 8 freshness | reference: subscriber lag of at most 1 s at p99 | flush interval, then the object write, then the subscriber discovering the new object (list or poll), then apply | 100 to 300 ms per object write at p99 (asm, S3 Standard), plus polling, plus apply; this fits only with a short flush interval and push notification | at risk | the writing instance notifies subscribers of the new position (removes polling); read the predicted next key instead of listing |
| 9 order per partition | all: order kept under load, delays, resends | the partition owner and the conditional create (ADR-138, ADR-156) | a conditional create admits one writer per position by design (doc: S3 supports `If-None-Match`) | reachable by design, to be proven (014.5) | — |
| 10 scale-out | production-like: at least 0.8 times linear from 1 to 4 instances | one reference database for synchronous writes; leader-only applier and jobs | gateway intake scales, the database and the leader-only applier do not (est) | not reachable for writes to one reference; at risk for reads | state the goal per bottleneck (gateway capacity versus database); route reads to subscribers (024 dependency); parallel apply (goal 4) |
| 11 overload | reference: clients slowed, latency bounded | the WebSocket session reads every message (`AutoDemanding`) and ends the session at 1,024 waiting messages (E-DDC-57) instead of slowing the client; credits are proposed, not built (ADR-143, 031) | a fast client is cut off instead of slowed down (code) | not reachable today | stop demanding WebSocket frames while the queue is full, so TCP slows the client (small change, keeps E-DDC-57 as a last resort); credits in protocol v2 (031) |
| 12 buffered writes | reference: answered within the flush interval plus 100 ms at p99 | one object write per chunk | S3 Standard's latency for small objects is about 100 to 200 ms (doc, first byte), and its p99 is higher (asm) | not reachable on S3 Standard; reachable on low-latency storage | a single-zone, low-latency storage class for the recent tier (single-digit ms, doc; costs cross-zone durability until it is copied, ADR change); a hedged second write after p90 (cost: requests); a target per storage class (maintainer) |
| 13 buffered reads | reference: read your own writes, log order | a read after an asynchronous commit waits for the leader-only applier (ADR-149) | correct by design; the read's latency is the apply lag (goals 4 and 8) | at risk (latency), reachable (correctness) | wait only for the client's own position (already); parallel apply (goal 4) |
| 14 parallel, dynamic buffers | production-like: buffers per schema and partition, any size, flushed in parallel | one chained checksum and one position sequence per schema (ADR-80, ADR-156) serialize appends | one sequence per schema caps appends at one object write at a time per schema: about 5 to 10 per second (est from goal 12) | not reachable with one chain per schema | a position sequence and checksum chain per partition, with a periodic cross-partition anchor (parallel flushes; ADR change of ADR-80 and ADR-156; replay merges partitions) |
| 15 log durability and integrity | all: S3's durability, gap-free positions, checksum detects any change | the storage's conditional create | S3: 99.999999999% and conditional writes (doc); whether SeaweedFS supports `If-None-Match` is unverified (asm) | reachable on S3; at risk on SeaweedFS | prove conditional creates in the storage contract test of ADR-155; record a deviation in `postgresql_database_issues.md` |
| 16 log throughput and replay | reference: catch up at least 10 times faster than the log grows | sequential object reads and the single apply connection | catch-up apply equals goal 4's limit, so a log growing at 20,000 rows/s needs 200,000 rows/s of apply (est) | not reachable | prefetch objects in parallel; parallel apply; start a new subscriber from a snapshot instead of replaying everything |
| 17 log retention and recovery | all: bounded size; resume at the last durable position, no duplicates | in OS-1 the proprietary log keeps every batch (ADR-156); many small objects | recovery is correct by design (ADR-118); the log's size grows without bound until the Iceberg tier exists | at risk | the Iceberg tier and its maintenance (`keep-the-transaction-log-in-iceberg-format`); compact recent small objects |
| 18 connections | reference: many sessions on few connections, bounded pool waits | each client logs in as its own role (ADR-58, ADR-145), so a connection can be shared only by sessions of the same role, and a session in a transaction holds its connection | connections grow with distinct roles and open transactions, up to PostgreSQL's `max_connections` (est) | at risk | pools per role with transaction-level sharing (014); the database's own connection limits per role (018.3); a design that logs in once and switches roles conflicts with ADR-58 and is not proposed |
| C6 reliable benchmarks | daily build: regression gate | shared CI runners vary from run to run | variance of shared runners exceeds a 5% gate (asm) | at risk | compare the ratio to a direct-connection run in the same job; repeat and gate on the median with its spread; a dedicated runner (cost) |
| C7 memory per session | all: bounded | 1,024 waiting messages of up to 1 MiB each, per session; whole results in autocommit (goal 2) | up to about 1 GiB per session (est from the defaults) | not reachable today | bound the waiting bytes, not the messages; stop demanding frames (goal 11); cursor reads (goal 2) |

The other constraints (1 batching, 2 partitions, 3 database settings, 4 object storage writes, 5 meters, 8 connection
configuration, 9 dynamic buffers, 10 one writer and checker per log format) have no limit the current architecture
breaks. 9 depends on goal 14's alternative.

**Effect on OS-1 (resolved, maintainer, 2026-12-10: "confirm all in OS-1"):** GH-37 now slows a fast WebSocket client
down by its waiting bytes instead of ending it (ADR-186, goals 11 and C7), and reads autocommit results with a cursor
(ADR-187, goal 2). The OS-2 alternatives are ADR-188 to ADR-191 (`proposed`); the goals still at risk are rows of
`doc/design/risks_and_technical_debt.md`.

## Dependencies

* `measure-the-gateways-throughput-against-direct-connections` (024: the harness this issue repeats and gates)
* `benchmark-ddc-jdbc-against-postgresqls-driver-with-rewind-bank-data` (013.1.1)
* `apply-client-transactions-in-adaptive-batches-with-backpressure` (031: batching and credits)
* `order-client-transactions-in-partitions-of-their-aggregate-roots` (014.5)
* `keep-each-aggregates-event-history-in-s3-compatible-object-storage` (009.8)
* `measure-the-postgresql-settings-os-1-depends-on-and-guide-the-dba` (018.3)
* `serve-many-sessions-with-few-database-connections` (014) and `manage-the-database-connections-of-replicable-schemas` (018.4)
* `buffer-asynchronous-writes-of-a-schema-in-the-gateway` (014.7) and `order-buffered-writes-with-producer-sessions-and-deadlines` (014.7.2)

A goal whose dependency is not done yet keeps its scenarios `@pending` and its trace item `proposed`. This issue can
start with the group, the trace items, the load profiles, the meters, and the benchmark gate.

## Demo Slice (Rewind Bank)

Rewind Bank's teller and `bank-app` load a million transfers through the gateway and read the statements back. The
operator's dashboard shows each objective, its error budget, and the deliberate refusals counted apart.

## Acceptance Criteria

* Every business quality goal above is a `req~` item in `doc/design/domain/requirements/quality/`. Each has at least one
  scenario that names its load profile, its yardstick, and its target, and a Cucumber test, or stays `@pending`
  while a dependency is open.
* Every technical quality goal above is a `constr~` item covered by an ADR with `impl` and `utest` or `itest`.
* `SpecificationLayoutTest`, ADR-9, and `doc/system_requirements.md` know the `quality` group; the trace passes.
* `doc/design/quality/load-profiles.md` and a baseline file hold the calibrated targets of each profile. A Benchmark
  run fails when a result falls past the baseline by more than its regression threshold.
* Every objective has a meter with an `outcome` tag. Deliberate refusals are counted apart and use no error budget,
  as a scenario shows.
* The user guide explains each objective, its meter, and its default target to an operator.
* On the production-like profile, the throughput of several connections in parallel through the gateway is judged
  against its direct baseline with ADR-193's 70% threshold, with the harness of
  `measure-the-gateways-throughput-against-direct-connections` (moved from that issue, maintainer, 2026-12-12).
* ADR-193 says how a change is measured: in the same run against the path without it, with at least 15 repeats on a
  shared machine, and a threshold judged only on a named load profile (maintainer, 2026-12-12; on one development
  machine five repeats moved a share by up to 15 points between identical runs,
  `doc/experiments/ddc-jdbc-benchmark.md`).
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [ ] Add the `quality` group to `SpecificationLayoutTest`, ADR-9, and `doc/system_requirements.md`.
- [ ] Write the 18 `req~` items with their scenarios, and the 10 `constr~` items with their covering ADRs.
- [ ] Write the load profiles and the provisional targets.
- [ ] Add the objective meters and their histogram buckets.
- [ ] Write the repeatable benchmark runner, the baseline file, and the regression gate.
- [ ] Write the acceptance tests (Benchmark on `reference`, fast variants on `development`), and the unit and
      integration tests of the constraints.
- [ ] Calibrate the targets with repeated runs, and fix them in the baseline.
- [ ] Extend ADR-193 with the same-run comparison, the number of repeats, and the load profile of a judged threshold.
- [ ] Judge the parallel throughput of `measure-the-gateways-throughput-against-direct-connections`'s harness on the
  production-like profile.
- [ ] Run the object storage contract test against Amazon S3 on the production-like profile
      (`AmazonS3ObjectStorageContractIT`, developer guide "Object storage") and record the result (GH-49's review, P1,
      maintainer, 2026-12-13).
- [ ] Update the `## Quality Goal Review` with the measurements (`question-the-architecture-against-the-quality-goals`).
- [ ] Update the user guide and `doc/design/quality_requirements.md`.
- [ ] Keep the security assessment current (`maintain-security-requirements`).
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* none yet; the issue specifies its requirements and constraints first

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

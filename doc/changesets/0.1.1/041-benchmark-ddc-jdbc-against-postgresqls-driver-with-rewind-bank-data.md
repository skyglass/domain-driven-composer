# GH-41 Benchmark ddc-jdbc Against PostgreSQL's Driver with Rewind Bank Data

**Milestone:** OS-1

## Goal

Measure what `ddc-jdbc`, the main client of OS-1, costs against PostgreSQL's own driver on real data, right after the
driver exists, so that its defects and slow paths are found and fixed before the demo (maintainer, 2026-12-10: "I would
like to have adapted jdbc-driver as main client and find and correct any issues as soon as possible and have some real
data benchmarking before the demo").

## Design (proposed, to be confirmed with the maintainer)

* **Three paths, the same workload:**
  1. PostgreSQL's JDBC driver directly on PostgreSQL (the baseline);
  2. PostgreSQL's JDBC driver through the gateway's PostgreSQL protocol (`serve-the-postgresql-protocol-through-traefik-and-drain-it`);
  3. `ddc-jdbc` over the gateway's WebSocket protocol through Traefik, HTTP/2, and Jetty, the benchmarked deployment.
* **All three languages (after the reference project, which benchmarks all three of its clients):** psycopg and pgx
  run the same workload directly on PostgreSQL and through the gateway's PostgreSQL protocol, beside the three Java
  paths, so the demo has numbers for every client of `write-synchronously-and-asynchronously-with-three-clients`.
* **Rewind Bank's data and work:** accounts, transfers, and card feed rows; a small volume by default, so that a local
  run takes minutes, and the full volume with `-Dbenchmark.volume=full` (after the reference project's subset and full
  dataset); the
  workload is Rewind Bank's: single-statement reads and writes, transactions of several statements, batch inserts, and
  a large result fetched in chunks.
* **Confirmed (maintainer, 2026-12-11):** the default volume is 10 000 accounts and 100 000 transfers, the full volume
  1 000 000 accounts and 10 000 000 transfers; the method, the gateway in a process of its own, and the threshold of a
  finding (more than 2 ms on the median latency, or throughput below 70% of the baseline) are ADR-193.
* **Measured:** latency per statement (median, p95, p99), transactions and batch rows per second, the time to fetch a
  large result, and the gateway's CPU and memory, each with the versions, hardware, and settings of the run.
* **A benchmark, not a gate:** tagged `Benchmark`, outside the pull-request check and the Daily CI; results go to
  `doc/experiments/ddc-jdbc-benchmark.md`, and every gap of more than the confirmed threshold against the baseline
  becomes a finding with its cause, fixed in this issue when it is a defect of the driver or the gateway, or handed to a
  backlog issue with the maintainer's confirmation.
* **Not here:** the per-stage benchmark and the prediction of horizontal scaling stay with
  `measure-the-gateways-throughput-against-direct-connections`.
* **Security:** none; the benchmark logs in with Rewind Bank's test clients and keeps no secret in its results.

## Dependencies

* `connect-with-the-jdbc-driver`
* `serve-the-postgresql-protocol-through-traefik-and-drain-it`

## Demo Slice (Rewind Bank)

Rewind Bank's transfers and card feed run through all three paths, and the demo shows the numbers side by side.

## Acceptance Criteria

* A benchmark run (`Benchmark`) measures the three Java paths, and psycopg and pgx directly and through the gateway, on
  the same Rewind Bank data and workload, at the default and the full volume, and its results
  with versions, hardware, and settings are recorded in `doc/experiments/ddc-jdbc-benchmark.md`.
* Every finding above the confirmed threshold has its cause recorded, and is fixed or handed to a confirmed backlog
  issue.
* The user guide's page on the driver states what it costs against PostgreSQL's own driver, with a link to the results.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Confirm the data volume, the workload, and the threshold with the maintainer.
- [x] Promote ADR-193 to `draft` with `Needs: itest` on the `Benchmark` test.
- [x] Write the benchmark for the three paths, with Rewind Bank's data.
- [x] Run it, record the results, and analyze each gap.
- [x] Fix the defects it finds, or hand them to confirmed backlog issues.
- [x] Add the cost to the driver's user-guide page.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* `dsn~benchmark-a-client-against-its-direct-baseline~1` (ADR-193)
* `dsn~route-by-a-snapshot-of-the-schema-configurations~1` (ADR-194, decided while implementing, maintainer 2026-12-11)

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, `doc/developer_guide.md` ("Workflow handoff", "Which checks to run when"),
`doc/design/testing_strategy.md`, `doc/design/architecture_decisions.md` (ADR-153, ADR-187), the changeset of
`connect-with-the-jdbc-driver`, `doc/user-guide/connect-with-the-jdbc-driver.md`, `doc/demo/rewind-bank/README.md`,
`PostgresqlOpenidLoginProbeIT` (psycopg and pgx in containers), the reference project's plan and changesets up to
2026-12-10 (no new work since the last synchronization).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion names its evidence: the run, the findings, the user guide, the demo slice | |
| trace-targets-exist | REQUIRED | PASS | ADR-193 (proposed) records the benchmark method; this issue promotes it with `Needs: itest` (maintainer, 2026-12-11) | |
| dependencies-done | REQUIRED | PASS | `serve-the-postgresql-protocol-through-traefik-and-drain-it` is done; `connect-with-the-jdbc-driver` is done once PR #40 merges | |
| open-questions-resolved | REQUIRED | PASS | volume, workload, and threshold confirmed (maintainer, 2026-12-11), in the Design and ADR-193 | |
| scope-stays-in-bounds | FLAG | PASS | per-stage numbers and scaling stay with `measure-the-gateways-throughput-against-direct-connections`; reconnect stays with `log-in-with-ddc-jdbc-through-traefik-and-keycloak-and-reconnect` | |
| failure-paths-tested | FLAG | PASS | the gateway runs in a process of its own for the benchmark, and its CPU and memory come from its own actuator (ADR-193, confirmed 2026-12-11) | |
| scales-without-architecture-change | FLAG | PASS | the benchmark measures one instance; nothing in it keeps state in one instance | |
| events-stay-the-source-of-truth | FLAG | PASS | no state is added | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1: no aggregate state; the benchmark is a client of the gateway | |

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| A benchmark run measures the three Java paths, and psycopg and pgx directly and through the gateway, on the same Rewind Bank data and workload, at the default and the full volume, with results, versions, hardware, and settings recorded | `DdcJdbcBenchmarkIT` (`Benchmark`, `ReverseProxy`, `[itest -> dsn~benchmark-a-client-against-its-direct-baseline~1]`): 1 test, 0 failures, 2026-12-11, at the default volume (10 000 accounts, 100 000 transfers, 1 min 39 s) and the full volume (1 000 000 accounts, 10 000 000 transfers, 2 min 38 s), seven paths, 3 repeats after a warm-up; both tables with versions, hardware, and settings in `doc/experiments/ddc-jdbc-benchmark.md`; `BenchmarkReportTest` (`[utest -> ...]`) proves the median, range, and threshold | Verified |
| Every finding above the threshold has its cause recorded, and is fixed or handed to a confirmed backlog issue | four defects fixed with their causes in the experiment (F1 zoned times, DB-9; F2 Nagle's algorithm on the gateway's connection to PostgreSQL, `ReferenceConnectorTest`; F3 one write per row in the relay, `CoalescingOutput` and `CoalescingOutputTest`; F4 a configuration read per statement, ADR-194, `SchemaConfigurationSnapshotTest`, `JdbcSchemaConfigurationsTest`); the test's SSH tunnel replaced by a direct route; the remaining large-result, batch, and `ddc-jdbc` transaction gaps handed to `013.1.4` and the serial transactions per second to `024` (both confirmed 2026-12-11, ADR-193 amended); `GatewayCucumberIT` 77 scenarios and the scoped check's `verify` green | Verified |
| The user guide's page on the driver states what it costs against PostgreSQL's own driver, with a link to the results | `doc/user-guide/connect-with-the-jdbc-driver.md`, "What it costs": the measured medians and rates of the three Java paths and the link to `doc/experiments/ddc-jdbc-benchmark.md` | Verified |
| The demo slice's documents or generated artifacts exist and are traced | Rewind Bank's transfers and card feed run through all seven paths; the numbers side by side in `doc/experiments/ddc-jdbc-benchmark.md`; ADR-193 and ADR-194 trace to their tests, and the trace passes in the scoped check | Verified |

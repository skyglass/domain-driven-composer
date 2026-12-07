# GH-6 Register Background Jobs and Purge Old Records

**Milestone:** OS-1

**Priority:** high, right after `adopt-the-spring-platform-and-the-general-architecture-tests` (maintainer, 2026-12-07).

## Goal

Give the gateway the startup and background-work architecture of the reference path before any feature adds a job: one
main scheduler that every job registers with in one bean, a watchdog that restarts an instance whose scheduler stopped,
a view of every job for operators, and the cleanup jobs that keep the configuration database small.

## Design (proposed, to be confirmed with the maintainer)

* **One handle on background work.** `BackgroundWork` (the shared `TaskScheduler`, the shared executor, and the
  `BackgroundJobs` registry, ADR-55) is what a class receives; none creates a thread, an executor, or a scheduler.
* **Adding a job is one bean.** Two registrars on the shared scheduler (ADR-158):
  * `InstanceJobRegistrar.register(name, interval, overdueLimit, job)`: a job of every instance (caches, the heartbeat);
  * `LeaderJobRegistrar.register(LeaderJobSettings)`: a job that runs once across the installation. Its first
    implementation runs on every instance, which is safe for the idempotent jobs of this issue;
    `run-scheduled-jobs-on-the-leader-only` replaces it with the leader election, and no job changes.

  A registration returns an `AutoCloseable` that stops the job with the application. A run that throws is logged and
  recorded, and the job runs again after its interval.
* **Ordered work without a thread.** `SerialExecutor`: tasks one at a time, in order, on the shared executor, with a
  bounded queue that refuses a task beyond its capacity.
* **The watchdog.** A heartbeat job (`ddc.gateway.background.heartbeat-interval`, default 5s,
  `ddc.gateway.background.heartbeat-misses`, default 3) proves that the scheduler ticks. Health indicator
  `backgroundWork`, part of liveness, is DOWN when the scheduler stopped ticking or the scheduler or executor stopped, so
  the orchestrator restarts the instance; an overdue job shows in readiness's details and in `ddc.gateway.job.overdue`.
  A failing dependency never touches liveness. No thread of its own: the indicators read the registry when probed.
* **The view for operators.** `/actuator/jobs` lists every job: its kind, interval, last start, last success, last
  failure (its exception type and time, never its message, which may hold a credential, ADR-136; the endpoint has no
  login until `secure-the-administration-api-with-keycloak-roles`), and whether it is overdue; `ddc.gateway.job.runs` and `ddc.gateway.job.failures` count runs per job.
* **The cleanup jobs** (ADR-159), on `LeaderJobRegistrar`, every `ddc.gateway.purge.interval` (default 1h), deleting
  what ended longer than `ddc.gateway.purge.retention` ago (default 7d), in batches:
  * completed event publications of the registry (Spring Modulith's own purge is off, so the deletion runs once, on the
    shared scheduler);
  * failed publications, the dead letters of ADR-134, after their retention, with a log line naming each one
    (maintainer, 2026-12-07: purged like the reference path, not kept forever);
  * processed marks of module listeners whose publication is gone (`ddc.module_event_processed`). The retention is
    therefore the idempotency window: an event resent after it has its effect again, and the user guide says so;
  * every `ExpiringRecords` bean a module offers for its own records: a later issue adds a source as one bean.
* **Startup checks.** The gateway refuses to start on a JVM whose default charset is not UTF-8 (ADR-135), with a message
  that names the fix (`-Dfile.encoding=UTF-8`). Waiting out a dependency outage at startup belongs to
  `define-degraded-operation-when-a-dependency-is-unavailable`.
* **Enforcement.** `BackgroundWorkArchitectureTest` also forbids `@Scheduled` and a `@Async` of the gateway's own outside
  the background package; `@ModuleEventListener` (ADR-134) is the one exception, and runs on the shared executor.
* Messages are plain until `build-messages-with-error-codes-and-mitigations` gives them their codes.

## Dependencies

* `adopt-the-spring-platform-and-the-general-architecture-tests`

## Demo Slice (Rewind Bank)

`curl /actuator/jobs` on a running gateway lists the heartbeat and the record purge with their last success; after the
purge interval, the completed event publications older than the retention are gone.

## Acceptance Criteria

* A job registered through either registrar runs on the shared scheduler at its interval, a failing run is recorded and
  the next one still runs, and closing the registration stops it (unit tests on a controllable clock).
* A scheduler that stops ticking turns liveness DOWN, and an overdue job shows in readiness's details and its metric,
  while liveness stays UP (`BackgroundJobsMonitoringTest`).
* `/actuator/jobs` lists every registered job with its last start, success, and failure (`GatewayApplicationIT`); a
  failure planted with a `Canary` in its message shows only its type and time (`BackgroundJobsTest`).
* The record purge deletes completed and failed publications and processed marks older than the retention, leaves
  younger ones, and deletes the records of every `ExpiringRecords` bean (`RecordPurgeIT` on the shared database).
* `SerialExecutor` runs tasks in order, keeps running after a failing task, and refuses a task beyond its capacity.
* A JVM whose default charset is not UTF-8 refuses to start with a message that names the fix.
* `BackgroundWorkArchitectureTest` fails on a fixture with `@Scheduled` and on one with its own `@Async`.
* ADR-158 and ADR-159 are `draft` with their evidence; every setting is in the user guide with its default.

## Tasks

- [x] Promote ADR-158 and ADR-159 to `draft` with their evidence.
- [x] Write `BackgroundWork`, `BackgroundJobs`, both registrars, and `SerialExecutor`, with their unit tests.
- [x] Write the heartbeat, the `backgroundWork` health indicator, the overdue readiness details, the metrics, and
      `/actuator/jobs`.
- [x] Write the record purge, `ExpiringRecords`, and `RecordPurgeIT`; turn off Spring Modulith's own purge.
- [x] Write the charset startup check.
- [x] Extend `BackgroundWorkArchitectureTest` with its fixtures.
- [x] Document the settings, `/actuator/jobs`, and the purge in the user guide.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* dsn~one-scheduler-one-executor~1
* dsn~background-jobs-through-registrars~1
* dsn~old-records-purged-after-their-retention~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, ADR-19, ADR-35, ADR-48, ADR-52, ADR-55, ADR-115 to ADR-118,
ADR-134, ADR-135, ADR-136, ADR-158, ADR-159, `run-scheduled-jobs-on-the-leader-only`,
`define-degraded-operation-when-a-dependency-is-unavailable`, `build-messages-with-error-codes-and-mitigations`, the
completed GH-4 changeset, and the reference path's background-work and record-purge design.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion names its test; ADR-158 and ADR-159 carry the trace | |
| trace-targets-exist | REQUIRED | PASS | ADR-55, ADR-158, ADR-159 exist | |
| dependencies-done | REQUIRED | PASS | GH-4 is complete | |
| open-questions-resolved | REQUIRED | PASS | G1: failed publications are purged after their retention, each logged (maintainer, 2026-12-07); G2: messages stay plain, `build-messages-with-error-codes-and-mitigations` converts them (maintainer, 2026-12-07) | |
| scope-stays-in-bounds | FLAG | PASS | leader election stays in 001.8, startup recovery in 001.4 | |
| failure-paths-tested | FLAG | PASS | G3 applied: `/actuator/jobs` shows a failure's type and time, proven with a `Canary` | |
| scales-without-architecture-change | FLAG | PASS | the registrars keep their interface when 001.8 adds the election | |
| events-stay-the-source-of-truth | FLAG | PASS | G4 applied: the retention is named as the idempotency window in ADR-159 and the user guide | |
| built-as-the-gateways-own-client | FLAG | PASS | jobs and marks stay under ADR-134's exception until the generated outbox | |

Product review: PASS - an operator sees every job and its last success at `/actuator/jobs`, and the configuration
database stops growing; signal: `ddc.gateway.job.*` metrics and the purge's deleted counts.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| A job registered through either registrar runs on the shared scheduler at its interval, a failing run is recorded and the next one still runs, and closing the registration stops it | `SharedSchedulerJobsTest` on a controllable clock: `runsAnInstanceJobOnTheSharedSchedulerAtItsInterval`, `recordsAFailedRunOfALeaderJobAndRunsItAgain`, `stopsAJobWhenItsRegistrationCloses`; `BackgroundJobsTest`; traced to `dsn~background-jobs-through-registrars~1`; passed 2026-12-07 | Verified |
| A scheduler that stops ticking turns liveness DOWN, and an overdue job shows in readiness's details and its metric, while liveness stays UP | `BackgroundJobsMonitoringConfigurationTest` (the criterion's `BackgroundJobsMonitoringTest`): `turnsLivenessDownWhenTheSchedulerStopsTicking`, `turnsLivenessDownWhenTheExecutorStopped`, `reportsAnOverdueJobInReadinessWhileLivenessStaysUp` (`ddc.gateway.job.overdue` = 1), `keepsLivenessUpWhileTheSchedulerTicks` | Verified |
| `/actuator/jobs` lists every registered job with its last start, success, and failure; a failure planted with a `Canary` shows only its type and time | `GatewayApplicationIT.listsTheBackgroundJobsAndKeepsLivenessUp` (200, `scheduler-heartbeat`, `record-purge` as `LEADER`, liveness UP); `BackgroundJobsTest.keepsOnlyTheTypeOfAFailureNeverItsMessage` (the `Canary` is absent from the snapshot and the endpoint's answer) | Verified |
| The record purge deletes completed and failed publications and processed marks older than the retention, leaves younger ones, and deletes the records of every `ExpiringRecords` bean | `RecordPurgeIT` on the shared database (2 of 2): 30-day-old rows deleted, 1-day-old rows kept, the registry's three kinds offered; `OldRecordPurgerUseCaseTest`, `ModuleEventRecordsConfigurationTest` (each failed publication named before deletion), `RecordPurgeJobTest`; Spring Modulith's completion mode pinned to `update`, so only the purge deletes; traced to `dsn~old-records-purged-after-their-retention~1` | Verified |
| `SerialExecutor` runs tasks in order, keeps running after a failing task, and refuses a task beyond its capacity | `SerialExecutorTest`: `runsTasksInOrderAndGoesOnAfterAFailure`, `refusesATaskBeyondItsCapacityAndAfterItCloses`, `needsACapacityOfAtLeastOne` | Verified |
| A JVM whose default charset is not UTF-8 refuses to start with a message that names the fix | `JvmDefaultsStartupCheckTest.refusesAJvmWhoseDefaultCharsetIsNotUtf8` (names `-Dfile.encoding=UTF-8`), `startsOnAUtf8Jvm`; `JvmDefaultsArchitectureTest` exempts only this check; ADR-135 `Needs: impl, utest` | Verified |
| `BackgroundWorkArchitectureTest` fails on a fixture with `@Scheduled` and on one with its own `@Async` | `BackgroundWorkArchitectureTest` with the fixtures `OwnScheduling` and `OwnAsync`; passed | Verified |
| ADR-158 and ADR-159 are `draft` with their evidence; every setting is in the user guide with its default | ADR-158 and ADR-159 `draft` with `Needs: impl, utest, itest`, the trace passes; the user guide's tables list `ddc.gateway.background.heartbeat-*` and `ddc.gateway.purge.*` with their defaults, and its section "Background jobs and the record purge" shows `/actuator/jobs` | Verified |

Checks, 2026-12-07:

* **Scoped verify:** gateway unit tests 76 of 76; `RecordPurgeIT` 2, `GatewayApplicationIT` 4 and `ModuleEventsIT` 6, all passed.
* **Coverage gate:** 97.9% of the 14 changed classes.
* **Grype:** 139 packages scanned, no vulnerability.
* **Sonar:** 0 issues, 0 hotspots; the maintainability ratchet is unchanged.
* **Modularity baseline (ADR-54, maintainer, 2026-12-07):** `operations.efferentCoupling` rises from 0 to 1, and
  `whole.normalizedCumulativeComponentDependency` from 0.455 to 0.545. The record purge in `operations` registers its
  leader job and reads the `ExpiringRecords` of the shared background work. Background work is a shared service that
  every module's jobs use, so this dependency is intended.

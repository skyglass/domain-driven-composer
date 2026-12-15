# GH-58 Run Scheduled Jobs on the Leader Only

**Milestone:** OS-1

## Goal

A job that must run once in the whole installation (the admission sweep of password sessions, later the grant
snapshot and partition maintenance) runs on one instance at a time, and another takes it over when that instance stops.

## Design

Copied from the reference project's leader-only jobs and their persisted heartbeats (maintainer, 2026-12-13: "copy
exactly"):

* **Starts and stops with leadership:** `LeaderOnlyJobRunner` schedules a job only while the state machine's
  `notifyLeaderReady` says this peer leads, and stops it at once on `notifyNotLeader` or when the peer closes; losing
  the leadership cancels the active run.
* **Heartbeat:** each success is a committed entry (`LeaderJobHeartbeats`, kept in the snapshot), so every instance
  reads when the job last succeeded, also after a restart; the overdue alert reads it.
* **Timeout and restart:** a run past its run timeout is cancelled and started again on the same instance.
* **Moving the job:** three local failures in a row transfer the leadership to another peer, at most once a minute;
  with no healthy peer it warns. A failure of a dependency only alerts (`LeaderJobFailureScope.DEPENDENCY`), because
  every instance sees the same outage. Each job states which of its failures are a dependency's.
* **Registry:** a leader job is `active` in `/actuator/jobs` only on the leader, and only an active job is overdue.
* **No `@Scheduled`:** `LeaderOnlyJobArchitectureTest` refuses it in production code.
* **Fencing, beyond the reference:** the record purge writes to PostgreSQL, not to a log a stale leader cannot commit
  to, so its transaction is fenced by the term (ADR-201, `sgc_gateway_leader_term`, `E-SGC-65`).
* Without an instance group the instance leads alone (`LeaderElection.alone()`).
* **Security:** availability (`thrt~a-former-leader-acts-after-its-successor~1`, threat model row T16, mitigated by
  ADR-196 and ADR-201).

## Contract

* **Precondition:** a job is registered with `LeaderJobRegistrar.register(settings, job)`.
* **Postcondition:** the job runs only while this instance leads; each success is committed as its heartbeat.
* **Invariants:** a run never outlives the leadership it started under; the heartbeat only moves forward; a write of a
  leader job never carries a term earlier than the newest one stored.
* **Transitions:** idle -> running (leader notified); running -> stopped (leadership lost, run cancelled); a run ->
  succeeded (heartbeat), timed out (cancelled, restarted), failed locally (counted; three in a row transfer the
  leadership), or failed by a dependency (alert only).
* **Interruption:** stopped before the run: the next leader runs it. Stopped during the run: the run is cancelled and
  its transaction rolls back. Paused while leading: its successor's term raises the fence, and the former leader's
  transaction is refused. Heartbeat lost after the work committed: the work happened once; the next success records it.

## Dependencies

* `adopt-the-spring-platform-and-the-general-architecture-tests`
* `register-background-jobs-and-purge-old-records`: its `LeaderJobRegistrar` gets the leader election here
* `run-one-raft-group-over-the-gateways-instances`: the Raft group whose leadership the jobs follow

## Demo Slice (Rewind Bank)

With three gateway instances in the demo (ADR-196: a majority survives one stopped instance), stopping the leader moves
its jobs to another within seconds; `/actuator/jobs` shows `active` on the instance where they run.

## Acceptance Criteria

* A job starts when its instance becomes leader, and stops at once when it loses leadership; two instances never run it
  at once, and a takeover happens within the election timeout (`LeaderElectionIT`).
* A stuck run is cancelled and restarted, with a simulated stuck job.
* An overdue job raises an alert, and a failure marked as a dependency's moves nothing.
* A repeatedly failing job with a local failure asks for a transfer, and with no healthy peer only alerts. The pause
  between transfers holds.
* A job's successful completion is a committed heartbeat that every instance reads; a failed, cancelled, or timed-out
  run leaves it unchanged.
* No production class uses `@Scheduled` (`LeaderOnlyJobArchitectureTest`).
* A write of a leader-only job that carries an earlier Raft term than the current one is refused in the configuration
  database's transaction, so a disconnected former leader changes nothing (ADR-201).
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Copy the reference's leader-job runner, settings, failure scopes, and registrar, with the leader notifications.
- [x] Persist each job's last success as a committed heartbeat.
- [x] Replace `@LeaderOnly` with the reference's architecture test: no `@Scheduled` in production code.
- [x] Write `LeaderElectionIT`.
- [x] Fence the record purge's transaction by the leader's term (Flyway V5, `LeaderTermFence`).
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected`; record the acceptance evidence.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| Starts and stops with leadership; never two at once; takeover within the election timeout | `LeaderOnlyJobRunnerTest.startsOnlyWhenLeaderAndStopsWhenLeadershipIsLost`, `LeaderElectionIT.runsAJobOnOneInstanceAtATimeAndMovesItWhenTheLeaderStops` | Verified |
| A stuck run is cancelled and restarted | `LeaderOnlyJobRunnerTest.cancelsAnOverdueRunAndStartsAnotherSlot` | Verified |
| Overdue alerts; a dependency's failure moves nothing | `LeaderOnlyJobRunnerTest.alertsOnceWhenTheDurableHeartbeatIsOverdue`, `dependencyFailureAlertsWithoutRequestingATransfer`, `LeaderOnlyJobsTest`, `RecordPurgeJobTest.reportsAnUnavailableConfigurationDatabaseAsADependencysFailure` | Verified |
| Repeated local failure transfers; no healthy peer only alerts; the pause holds | `LeaderOnlyJobRunnerTest.repeatedLocalFailureRequestsOneTransferDuringThePause`, `LeaderOnlyJobsTest.transfersTheLeadershipAfterThreeLocalFailuresAndAlertsOnADependencysFailure`, `LeaderElectionIT.transfersTheLeadershipWhenAJobKeepsFailingLocally`, `RatisInstanceGroupTest.transfersNoLeadershipWithoutAnotherPeer` | Verified |
| The committed heartbeat is read everywhere; an unsuccessful run leaves it unchanged | `LeaderJobHeartbeatsTest`, `InstanceGroupLeaderElectionTest`, `LeaderElectionIT` (a follower reads it), `LeaderOnlyJobRunnerTest.timeoutDoesNotAdvanceTheDurableHeartbeat` | Verified |
| No `@Scheduled` in production code | `LeaderOnlyJobArchitectureTest.productionCodeUsesNoSpringScheduledMethods` | Verified |
| An earlier term's write is refused in the configuration database's transaction | `RecordPurgeIT.refusesThePurgeOfAFormerLeaderInItsOwnTransaction` (`E-SGC-65`), `OldRecordPurgerUseCaseTest.deletesNothingWhenTheFenceRefusesAFormerLeader` | Verified |
| The demo slice's documents are traced | the demo slice and the user guide's background jobs section; the trace step of `scripts/local-ci.sh --affected` | Verified |

## Trace Targets

* dsn~one-scheduler-one-executor~1
* dsn~raft-groups-coordinate-the-gateway~1
* dsn~restart-only-when-the-previous-execution-cannot-act~1 (promoted to draft here)

## Planning Audit

Overall: PASS

Sources read: AGENTS.md, PLAN.md, doc/developer_guide.md, ADR-55, ADR-158, ADR-159, ADR-196, ADR-201, the operations
model and glossary, the user guide's background jobs and instance group sections, the security assessment, the
changesets of `register-background-jobs-and-purge-old-records` and `run-one-raft-group-over-the-gateways-instances`.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion has a test (see Acceptance Evidence) | |
| trace-targets-exist | REQUIRED | PASS | ADR-55 and ADR-196 are draft; ADR-201 is promoted here | |
| dependencies-done | REQUIRED | PASS | all three are in doc/changesets | |
| open-questions-resolved | REQUIRED | PASS | the demo slice said two instances, which ADR-196 rules out; corrected to three | |
| scope-stays-in-bounds | FLAG | PASS | the admission sweep and grant snapshot register later, through the same registrar | |
| failure-paths-tested | FLAG | PASS | lost leadership, a stuck run, local and dependency failures, no healthy peer, an earlier term | |
| scales-without-architecture-change | FLAG | PASS | one Raft group over every instance (ADR-196) | |
| events-stay-the-source-of-truth | FLAG | PASS | the term table is a fence, not state; phase 3 moves configuration onto aggregates | |
| built-as-the-gateways-own-client | FLAG | PASS | before phase 3, the configuration stays in plain SQL tables (AGENTS.md, build order) | |
| contract-derived-before-code | FLAG | PASS | see Contract | |

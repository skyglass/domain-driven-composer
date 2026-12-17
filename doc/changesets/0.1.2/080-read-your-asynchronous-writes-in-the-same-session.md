# GH-80 Read Your Asynchronous Writes in the Same Session

**Milestone:** OS-1

## Goal

Let a client read what it wrote asynchronously in the same session, and keep the order of its own session: a read, or
a synchronous statement, after an asynchronous commit waits for that commit's apply (split from
`buffer-asynchronous-writes-of-a-schema-in-the-gateway`, G3 of its gap review, maintainer, 2026-12-14).

## Design (gap review confirmed by the maintainer, 2026-12-17)

* A read in the same session after an asynchronous commit waits for that commit's apply, up to
  `sgc.gateway.buffer.read-your-writes-timeout` (5 s), then is answered with a warning code and a mitigation.
* A synchronous statement after asynchronous ones of the same session waits for their apply first (ADR-180).
* The session's instance learns the applied position of the leader's applier without a commit per client transaction
  and without polling the reference per statement (ADR-52): it waits until the applied position that the instance group
  carries to every peer (`BufferedWriteLogPositions`) reaches the session's write, and applying that entry wakes the
  waiting session. A lost position entry delays the wait until the next batch, at most the timeout (G1).
* The session keeps the write-log position of its last asynchronous commit per schema; a read or a synchronous
  statement waits only for the schema it uses (G2).
* After the timeout, a read is answered with its warning; a synchronous statement is refused with an error code whose
  mitigation says to retry once the writes are applied, so the session's order holds (G3).
* Out of scope: a write that became a dead letter (a data error) is passed by the applied position, so the read goes on
  without it; reporting the dead letter belongs to `033.2.8` (G4).
* Signal: the metric `sgc.gateway.buffer.read-your-writes.wait` (the time a session waited) and the count of warnings
  after the timeout; the scenario with the session on another instance than the applier runs on the three-instance
  harness with the tests' short intervals (G5).
* Waiting holds no thread and no connection (virtual threads, ADR-180).

## Dependencies

* `buffer-asynchronous-writes-of-a-schema-in-the-gateway`

## Demo Slice (Rewind Bank)

`payments-feed` writes an authorization asynchronously and reads it back at once in the same session.

## Acceptance Criteria

* A read after an asynchronous commit sees it, or warns with a mitigation after the timeout.
* A synchronous transaction after asynchronous ones of the same session runs after their apply, with the database's
  own answer.
* The session's instance and the applier's leader may be different instances.
* A synchronous statement that still waits after the timeout is refused with an error code and a mitigation.
* The wait time is visible in `sgc.gateway.buffer.read-your-writes.wait`.

## Tasks

- [x] Specify the scenarios of `req~write-asynchronously-into-a-buffered-schema~1` for the session's order.
- [x] Write the wait for the applied position, its timeout, and its warning code.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* req~write-asynchronously-into-a-buffered-schema~1
* dsn~synchronous-transaction-applied-alone~1

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| A read after an asynchronous commit sees it, or warns with a mitigation after the timeout | `scn~write-intake.asynchronous-write-acceptor-lets-the-session-read-its-asynchronous-write~1` (the read answers 1) and `scn~write-intake.asynchronous-write-acceptor-warns-a-read-that-waited-too-long~1` (`W-SGC-120` while the apply is held), `GatewayCucumberIT`, 2026-12-17; `scn~domain-own-asynchronous-writes_answers-a-late-statement-by-its-kind~1`; `StatementForwarderUseCaseTest.aReadThatWaitedTooLongRunsWithAWarningAndKeepsWaitingNextTime` | Verified |
| A synchronous transaction after asynchronous ones of the same session runs after their apply, with the database's own answer | `scn~write-intake.asynchronous-write-acceptor-runs-a-synchronous-write-after-the-sessions-asynchronous-ones~1` (`UPDATE 1` on the row the asynchronous deposit wrote) | Verified |
| The session's instance and the applier's leader may be different instances | the wait is woken by the applied-position entry that the instance group delivers to every peer, not by the applier: `BufferedWriteLogPositionsTest.wakesAWaitForTheAppliedPositionOnceTheGroupsAppliedEntryReachesIt` and `wakesAWaitWhoseAppliedPositionArrivesWithASnapshot`; the group's delivery to every peer is proven by `BufferedWriteLogOnTheInstanceGroupTest`; no test runs two gateways | Verified |
| A synchronous statement that still waits after the timeout is refused with an error code and a mitigation | `scn~write-intake.asynchronous-write-acceptor-refuses-a-synchronous-write-that-waited-too-long~1` (`55000`, `E-SGC-121`); `StatementForwarderUseCaseTest.aSynchronousStatementThatWaitedTooLongIsRefusedAndFailsItsTransaction` | Verified |
| The wait time is visible in `sgc.gateway.buffer.read-your-writes.wait` | the late wait is counted in the warning scenario; `WriteIntakeAsynchronousWritesTest.waitsForTheAppliedPositionAndMeasuresTheWait` and `stopsWaitingAtTheTimeoutOrAFailureAndForgetsTheWait` | Verified |

A read of another schema does not wait (`scn~write-intake.asynchronous-write-acceptor-reads-another-schema-without-waiting~1`).

Checks, 2026-12-17: `scripts/local-ci.sh --affected` passed in 8 minutes (verify, project files, workflow lint, secret scan, the
JDK 27 build, the coverage gate, the dependency scan); unit coverage of the 11 changed classes 94.3%. Security: no new
threat; the wait holds no connection and no transaction of the configuration database, is bounded by the timeout, and
the warning and the refusal name only the session's own schemas. Sonar, in the final pre-merge check: the
four findings in this change are fixed, and the five that remain are outside it.

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, ADR-52, ADR-149, ADR-180, `BufferedWriteAppliedPositions`,
`ObjectStorageLoggedAsynchronousWrites`, the reference project's apply design (waits use the applied position; it has no
read-your-writes issue), the changeset of GH-78.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion maps to the scenarios of `req~write-asynchronously-into-a-buffered-schema~1` | |
| trace-targets-exist | REQUIRED | PASS | both exist | |
| dependencies-done | REQUIRED | PASS | the buffered writes are merged | |
| open-questions-resolved | REQUIRED | PASS | G1 to G5 confirmed by the maintainer, 2026-12-17 | |
| scope-stays-in-bounds | FLAG | PASS | dead letters stay with 033.2.8 (G4) | |
| failure-paths-tested | FLAG | PASS | the timeout of a read and of a synchronous statement | |
| scales-without-architecture-change | FLAG | PASS | the applied position is already replicated to every peer | |
| events-stay-the-source-of-truth | FLAG | PASS | | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1: no aggregate yet (Build order) | |

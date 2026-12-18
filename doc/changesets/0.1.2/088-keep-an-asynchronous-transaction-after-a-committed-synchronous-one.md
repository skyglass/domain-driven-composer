# GH-88 Keep an Asynchronous Transaction After a Committed Synchronous One

**Milestone:** OS-1

## Goal

A client whose PostgreSQL session committed a synchronous transaction can write asynchronously on the same session:
a client library found that `BEGIN; SELECT 1; COMMIT;` followed by `BEGIN; /* sgc: async key='…' */ INSERT …;
COMMIT;` on one session gets no `W-SGC-96` and is never applied, without an error or a dead letter, while the same
sequence after a `ROLLBACK` works (gateway commit `0a4ef5e`; maintainer, 2026-12-18: "confirm all"). A pooled connection that served one synchronous
transaction loses the next asynchronous save silently.

## Design

* A regression scenario of `asynchronous-write-acceptor` with the client library's exact sequence, red first, finds
  where the session's state after the synchronous `COMMIT` keeps the next transaction's mode or its answer.
* **The cause (found red first, 2026-12-18):** pgjdbc prepares its `COMMIT` as a named statement at a connection's
  first commit and afterwards sends only `Bind` and `Execute` of it (DB-12); the PostgreSQL session relay decided a
  statement only at its `Parse`, so the second commit passed to the database, which ended the transaction without its
  held writes. The fix: the relay decides a named statement it passed to the database again at each `Bind`, from its
  text; when the decision is now the gateway's (`Deferred`) it answers the portal itself, and when it is a refusal it
  refuses the rest until `Sync`.
* **Contract:** precondition: a session in a transaction that holds asynchronous writes; postcondition: the client's
  `COMMIT`, however its driver sends it, reaches the gateway's decision, which answers `W-SGC-96` and logs the writes,
  or refuses with an error code. Interruption: a lost connection before the `COMMIT` rolls the database's transaction
  back and logs nothing, as before.
* Every asynchronous transaction ends in exactly one of: answered with `W-SGC-96` and logged, or refused with an error
  code; a check that no path ends without either guards it.

## Dependencies

* `buffer-asynchronous-writes-of-a-schema-in-the-gateway`

## Demo Slice (Rewind Bank)

The teller's pooled connection books a synchronous transfer and then an asynchronous deposit; the deposit is answered
and applied.

## Acceptance Criteria

* The sequence above is answered with `W-SGC-96` and its row is applied once; also with an explicit `SELECT` that
  reads a buffered schema in the first transaction.
* No asynchronous transaction ends without an answer or a refusal.

## Tasks

- [x] Write the regression scenario, red first.
- [x] Decide a named statement again at each `Bind` in the PostgreSQL session relay; a unit test with a `COMMIT`
  prepared before the held writes, red without the fix; record DB-12.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected` (tests, trace, JDK 27 green; coverage 89.2% fixed by two branch tests, recheck
  90.7%, Grype clean); Sonar waits for the final pre-merge check; record the acceptance evidence.

## Trace Targets

* `dsn~buffered-asynchronous-writes~1`

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The sequence is answered with `W-SGC-96` and its row applied once; also with a `SELECT` of a buffered schema in the first transaction | `scn~write-intake.asynchronous-write-acceptor-takes-a-transaction-after-a-committed-synchronous-one~1` (both examples), red without the fix, green with it, in `GatewayCucumberIT` | Verified |
| No asynchronous transaction ends without an answer or a refusal | `PostgresqlWireProtocolServerTest.decidesANamedStatementAgainAtEachBindSoThatACommitPreparedBeforeEndsTheHeldWrites` (red without the fix), `refusesABindOfANamedStatementWhoseDecisionIsNowARefusal`, `refusesABindThatTheGatewayAnswersAfterADatabaseStatementBeforeTheSameSync` | Verified |

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, this issue, `doc/developer_guide.md` ("Workflow handoff"), the scenarios of
`asynchronous-write-acceptor`, `PostgresqlSessionRelay`, `StatementForwarderUseCase`, `ClientTransaction`,
`NeutralSession`, `doc/design/postgresql_database_issues.md`, backlog `014.8`.

| Gate | Kind | Result | Evidence | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | the regression scenario and the relay's unit test | |
| trace-targets-exist | REQUIRED | PASS | `dsn~buffered-asynchronous-writes~1` | |
| dependencies-done | REQUIRED | PASS | `buffer-asynchronous-writes-of-a-schema-in-the-gateway` is done | |
| open-questions-resolved | REQUIRED | PASS | the neutral protocol's criterion moved to `014.8` (maintainer, 2026-12-18: "confirm") | |
| scope-stays-in-bounds | FLAG | PASS | asynchronous writes through the database-neutral protocol arrive with `014.8`, which took the criterion | |
| failure-paths-tested | FLAG | PASS | a `COMMIT` prepared before the held writes; the refusal path of a re-decided `Bind` reuses the `Parse` path | |
| events-stay-the-source-of-truth | FLAG | PASS | the fix changes only which statements reach the gateway's decision; the write log stays the source of the held writes | |
| built-as-the-gateways-own-client | FLAG | PASS | no new state or lifecycle | |

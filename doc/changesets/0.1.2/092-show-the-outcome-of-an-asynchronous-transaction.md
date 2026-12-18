# GH-92 Show the Outcome of an Asynchronous Transaction

**Milestone:** OS-1

## Goal

A client learns whether its asynchronous transaction was applied, became a dead letter, or changed no row, by its
idempotency key, without `SELECT` on the gateway's apply schema, which holds the dead letters of every schema
(D4, (handoff of a client library of the gateway, maintainer, 2026-12-17: "confirm all")).

## Design

* A gateway statement `SHOW GATEWAY OUTCOME '<idempotency key or transaction ID>'` answers one row per transaction:
  schema, position, transaction ID, state, the row counts of its statements, and a dead letter's SQLSTATE and error
  code.
* **One source (G1, maintainer, 2026-12-18: "confirm all"):** it answers from the instance group only, on any instance: the remembered keys and the
  outcomes of `record-asynchronous-writes-that-changed-no-row`; never the database's message of a dead letter, which
  may hold values and stays in the apply schema for the DBA.
* **The windows (G2, maintainer, 2026-12-18: "confirm all"):** the states are `buffered` (known, above the group's applied position), `applied` with
  its row counts, `applied` without row counts (applied before the outcomes were kept, or its outcome left the
  window), and `dead letter`; a key or ID the last 100,000 transactions no longer hold answers no row, and the user
  guide says so. This corrects GH-86's N3, which promised a state from the write log for any key.
* **By transaction ID (G3, maintainer, 2026-12-18: "confirm all", as clients of a sibling gateway look their outcomes up):** the statement also takes the
  transaction ID the client got with `W-SGC-96`, which is unguessable; it answers any role that may use the schema.
* **A key answers only its own role (G4, maintainer, 2026-12-18: "confirm all"):** keys are guessable, so a key answers only the transactions its own
  role wrote; the remembered key keeps the role (snapshot format 6), so the statement never reveals another client's
  transaction, as `thrt~a-reused-idempotency-key-reveals-another-transaction~1` requires.
* **The schemas:** it answers only for schemas the client's role may use, decided as `SHOW GATEWAY SCHEMAS` decides
  (ADR-173).
* **Lost updates by a version guard (D5 and G5, maintainer, 2026-12-18: "confirm all"):** the user guide recommends a `BEFORE UPDATE OF version`
  trigger that raises unless `NEW.version = OLD.version + 1`, under an advisory transaction lock, and an `UPDATE` that
  sets the version without a version predicate (H2, maintainer, 2026-12-18: "confirm all"); a predicate would only change no row. The trigger's
  `P0001` is a data error, so the whole transaction becomes a dead letter under its key, which the statement shows.
* **Reads wait for their own writes (D7, (handoff of a client library of the gateway, maintainer, 2026-12-17: "confirm all")):** a client reported that a read naming the written table did not
  wait; a probe with an unqualified table name in the same session settles it, and a failure becomes a regression
  scenario of `read-your-asynchronous-writes-in-the-same-session`. **Probe (2026-12-18):** with the session's search path
  `transfers`, a qualified asynchronous `INSERT` and then `SELECT count(*) FROM transfer WHERE id = 24` waited for the
  write: with the apply held it answered 0 with `W-SGC-120` after the timeout, and without the hold it answered 1
  without the notice. The report does not reproduce, so no regression scenario is added.
* **Waiting for an outcome (maintainer, 2026-12-18: "confirm all", after a client library's question):** `SHOW GATEWAY OUTCOME '<key>' WAIT
  '<duration>'` answers once the transaction is applied or a dead letter, or after the duration, at most
  `sgc.gateway.buffer.read-your-writes-timeout`, with its state then; the wait holds no thread, as the read-your-writes
  wait (ADR-180), so a client needs no polling loop of its own.
* **The owner (G6, maintainer, 2026-12-18: "confirm all"):** the use case `asynchronous-outcome-reporter` under
  `req~write-asynchronously-into-a-buffered-schema~1`, with its scenarios, its `uc~` item, its Code Mapping row, and its
  glue.
* **Decisions of the scenarios (maintainer, 2026-12-18: "confirm all"):**
  * O1: the instance group remembers every asynchronous transaction, with or without a key, in one window of the last
    100,000: its transaction ID, schema, position, key, and role; a key finds its transaction through it (snapshot
    format 6).
  * O2: a key's role is the session's current role when it wrote, the role the resend digest compares.
  * O3: a dead letter's error code is `W-SGC-97`, the code its session is told.
  * O4: the columns are `schema`, `position`, `transaction_id`, `state`, `row_counts` (text such as `1,0`),
    `sqlstate`, and `error_code`; `WAIT` takes a PostgreSQL interval such as `'1 s'` or `'500 ms'`.
* **Security:** the answer is filtered by the role's own rights; the statement is audited like the other `SHOW GATEWAY`
  statements.

## Dependencies

* `record-asynchronous-writes-that-changed-no-row`
* `remove-pass-through-declarations-and-require-an-existing-schema` (GH-74)

## Demo Slice (Rewind Bank)

The teller's transfer is refused by the account's version guard; the teller asks for its outcome by key and sees the
dead letter, without any grant on the gateway's tables.

## Acceptance Criteria

* `SHOW GATEWAY OUTCOME` answers `buffered`, `applied` with the row counts of its statements, and `dead letter` with
  its SQLSTATE and error code, by key and by transaction ID, for a schema the role may use, and no row for a key of
  another schema; it never shows the database's message.
* A key answers only the transactions its own role wrote; another role gets no row for it, but gets the row by the
  transaction ID when it may use the schema.
* A key or ID outside the last 100,000 transactions answers no row, and the user guide says so.
* A transaction refused by the user guide's version-guard trigger is a dead letter under its key with `P0001`, shown
  by the statement.
* The probe of a read that names the written table unqualified is recorded, with its regression scenario if it fails.
* `WAIT` answers as soon as a buffered transaction is applied, and after its duration with `buffered` when it is not.
* The user guide shows the statement and the version guard, with an example.

## Tasks

- [x] Write the scenarios, red first; the probe of the read.
- [x] Keep the role with the remembered key; answer the statement from the instance group; check the role as `SHOW GATEWAY SCHEMAS` does.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| `buffered`, `applied` with row counts, `dead letter` with SQLSTATE and error code, by key and by ID, for a usable schema; never the message | `scn~write-intake.asynchronous-outcome-reporter-shows-a-buffered-transaction~1`, `-shows-an-applied-transaction-with-its-row-counts~1`, `-shows-a-dead-letter-with-its-sqlstate-and-error-code~1`, `-finds-a-transaction-by-its-transaction-id~1`, `-answers-no-row-for-a-schema-the-role-may-not-use~1` (`GatewayCucumberIT`, 9 of 9 green); `dom~asynchronous-outcome~1` (`AsynchronousOutcomeDomainAcceptanceTest`) | Verified |
| A key answers only its own role; another role gets the row by ID | `scn~write-intake.asynchronous-outcome-reporter-answers-another-role-only-by-the-transaction-id~1`; `dom~known-transaction~1` (`KnownTransactionDomainAcceptanceTest`); `AsynchronousOutcomeReporterUseCaseTest` | Verified |
| A key or ID outside the last 100,000 transactions answers no row; the user guide says so | `scn~write-intake.asynchronous-outcome-reporter-answers-no-row-for-an-unknown-key~1`; `BufferedWriteLogPositionsTest.remembersOnlyTheNewestKeys` (the eldest leaves the window); user guide "The outcome of an asynchronous transaction" | Verified |
| The version guard's refusal is a dead letter with `P0001`, shown by the statement | `scn~write-intake.asynchronous-outcome-reporter-shows-a-transaction-the-version-guard-refused~1`, with the user guide's setup part `version-guard` | Verified |
| The probe of an unqualified read is recorded | Design, D7: the probe passed (held: 0 with `W-SGC-120`; applied: 1), no regression scenario needed | Verified |
| `WAIT` answers once applied, and after its duration with `buffered` | `scn~write-intake.asynchronous-outcome-reporter-waits-for-the-apply~1`; `dom~outcome-report~1` (`OutcomeReportDomainAcceptanceTest`); `AsynchronousOutcomeReporterUseCaseTest.waitsAtMostTheLongestWaitAndAnswersAsSoonAsTheTransactionIsApplied` | Verified |
| The user guide shows the statement and the version guard, with an example | `doc/user-guide/README.md` "The outcome of an asynchronous transaction"; `doc/user-guide/set-up-the-database.md` part `version-guard`, run by the scenario and `FreshDatabaseSetupTest` | Verified |

## Trace Targets

* dsn~buffered-asynchronous-writes~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, this issue, GH-84 (`RememberedKey`, the window of 100,000 keys, and the threat of a
reused key, `thrt~a-reused-idempotency-key-reveals-another-transaction~1`), GH-86 (outcomes on the applied entry, without
messages, the window of 100,000 outcomes), ADR-149, ADR-173, ADR-210, `BufferedWriteLogPositions`, and the reference
project's GH-269 (a client learns an outcome by its transaction ID, `read-your-own-writes-through-the-driver`).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion has a scenario of `asynchronous-outcome-reporter` (G6) or a Task | |
| trace-targets-exist | REQUIRED | PASS | ADR-149, ADR-173 | |
| dependencies-done | REQUIRED | PASS | GH-86 and GH-74 are done | |
| open-questions-resolved | REQUIRED | PASS | G1 to G6 confirmed on 2026-12-18 | |
| scope-stays-in-bounds | FLAG | PASS | | |
| failure-paths-tested | FLAG | PASS | a key outside the window (G2), another role's key (G4) | |
| scales-without-architecture-change | FLAG | PASS | every instance answers from the instance group | |
| events-stay-the-source-of-truth | FLAG | PASS | | |
| built-as-the-gateways-own-client | FLAG | PASS | | |

Findings of the merge review of GH-86 (2026-12-18), confirmed by the maintainer the same day ("confirm all") and written into the Design:

* **G1 (one source):** the design answers from the instance group "without reading the apply schema", but the Tasks
  read the apply schema, and the design shows a dead letter's message, which GH-86 keeps out of the group on purpose
  (it may hold values). The statement answers from the instance group only, with the dead letter's SQLSTATE and its
  error code, never the message; the message stays in the apply schema for the DBA.
* **G2 (the windows):** a transaction is found by its key only while the remembered keys hold it (100,000), and its row
  counts only while the outcomes do (100,000). States: `buffered` (known, above the group's applied position),
  `applied` with row counts, `applied` without row counts (applied before GH-86, or its outcome dropped), `dead
  letter`; a key outside the window answers no row, and the user guide says so. This corrects GH-86's N3, which
  promised a state from the write log for any key.
* **G3 (by transaction ID, after the reference project's GH-269):** the statement also takes the transaction ID the
  client got with `W-SGC-96`, which is unguessable, as the reference project's clients look their outcomes up.
* **G4 (another role's key):** keys are guessable (`pay-4721`), so a role that may use a schema could learn another
  client's transaction ID and outcome by its key, which GH-84 just closed for resends. A key answers only the
  transactions its own role wrote: the remembered key keeps the role (snapshot format 6); the transaction ID answers
  any role that may use the schema.
* **G5 (the version guard):** a trigger's `P0001` is a data error, so the applier keeps the transaction as a dead
  letter, as GH-86's apply does today; a scenario proves it with the trigger of the user guide.
* **G6 (the owner):** a use case `asynchronous-outcome-reporter` under
  `req~write-asynchronously-into-a-buffered-schema~1`, with its scenarios, its `uc~` item, its Code Mapping row, and
  its glue.

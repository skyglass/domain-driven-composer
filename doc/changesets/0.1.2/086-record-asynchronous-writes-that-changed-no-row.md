# GH-86 Record Asynchronous Writes That Changed No Row

**Milestone:** OS-1

## Goal

An operator and a client see when an asynchronous `UPDATE` or `DELETE` changed no row at apply: today it counts as
applied and leaves no trace, so a write that lost a race to another one is a silent lost update (D3, (handoff of a client library of the gateway, maintainer, 2026-12-17: "confirm all")).

## Design

* **Outcome entries (R1, from the reference project, merge review of GH-82, maintainer, 2026-12-17: "confirm all"):** for each apply commit, the leader proposes one entry to the
  instance group that names every transaction of the commit with its row count per statement, or a dead letter with its
  SQLSTATE and message; a write that changed no row is a row count of 0 there, and needs no table of its own. An outcome
  entry never causes a commit, and the apply's lag leaves outcome entries out. `apply_batch` gets a counter of the
  writes that changed no row.
* **On the applied entry (N1, maintainer, 2026-12-18: "confirm all"):** the outcomes ride on the `buffered-write-applied` entry, which the leader
  already proposes once per apply commit and which wakes nothing and counts for no lag; ADR-210 records the decision.
* **Nothing lost (N2, after the reference project's kept outcomes, maintainer, 2026-12-18: "confirm all"):** `MemberApplied` gets a row count per
  statement, and `apply_batch` keeps the commit's outcomes (positions, transaction IDs, keys, row counts per statement,
  a dead letter's SQLSTATE) in a column of the same commit; an applied entry carries the outcomes of every commit after
  the group's applied position, so a failed proposal or a leader that stopped after its commit loses nothing. Unlike the
  reference project, asynchronous outcomes are kept too: here they are the signal.
* **Bounded (N3, maintainer, 2026-12-18: "confirm all"):** the group's state keeps the outcomes of the last 100,000 transactions, as the remembered keys;
  older outcomes stay in `apply_batch`, and `show-the-outcome-of-an-asynchronous-transaction` answers a key outside the
  window with its state from the write log and without row counts.
* **Once (N4, ADR-115 to ADR-118, maintainer, 2026-12-18: "confirm all"):** a peer that applies one applied entry twice, or an older one after a newer,
  records each outcome once.
* **The operator's signal (P1, maintainer, 2026-12-18: "confirm all"):** the metric `sgc.gateway.apply.unchanged-writes` per reference and schema; one
  `W-SGC-` log line per transaction names the schema, the transaction, the key, and its statements that changed no row,
  with the mitigation: guard the row by a version column (see `show-the-outcome-of-an-asynchronous-transaction`), or
  write synchronously when the row count matters; the user guide shows the query of `apply_batch` that finds them by
  key.
* An `INSERT ... ON CONFLICT DO NOTHING` that inserted nothing is recorded too; a write that is meant to change no row
  stays a decision of the client, so the record is a signal, never a refusal.
* **Security:** an outcome entry holds no bound values, only positions, IDs, keys, and counts.

## Dependencies

* `buffer-asynchronous-writes-of-a-schema-in-the-gateway`

## Demo Slice (Rewind Bank)

Two tellers book against the same account version asynchronously; the second update changes no row, and the operator
finds it with its key.

## Acceptance Criteria

* Every apply commit has one outcome entry in the instance group with each transaction's row count per statement, or
  its dead letter; every instance reads the same outcomes.
* An asynchronous `UPDATE` of a row that another write changed first shows a row count of 0 in its outcome, and is
  logged with the warning code; the batch's counter is the number of such writes.
* A leader that stopped between the apply commit and its outcome entry, or whose proposal failed, carries the missing
  outcomes in its next applied entry, once (N2).
* The group's state keeps at most the outcomes of the last 100,000 transactions, also across a snapshot (N3).
* A peer that applies one applied entry twice, or an older one after a newer, records each outcome once; a test resends
  it (N4).
* The metric `sgc.gateway.apply.unchanged-writes` counts the writes that changed no row, and the user guide shows how
  to find them by key (P1).

## Tasks

- [x] Write the scenarios of `buffered-batch-applier` and the domain scenarios of `dom~unchanged-write~1` (written before the code, not run red on their own).
- [x] Record the row counts per statement in `PostgresqlLogApplier` and `apply_batch`, carry them on the applied entry, and keep them in the instance group; unit tests for the entry, the window, the redelivery, the lost report, and the metric.
- [x] Extend ADR-210 and the user guide.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected` and record the acceptance evidence; Sonar follows in the final pre-merge check.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| Every apply commit has one outcome entry in the instance group with each transaction's row count per statement, or its dead letter; every instance reads the same outcomes | `BufferedBatchApplierUseCaseTest.reportsEachCommitWithTheOutcomesTheInstanceGroupDoesNotKnowYet`; `BufferedWriteLogPositionsTest.recordsEachOutcomeOnceOnEveryPeerWhateverEntryCarriesItAndKeepsItInTheSnapshot` (two peers, two orders of entries); `PostgresqlLogApplierIT.keepsEachTransactionsRowCountsPerStatementWithItsCommitAndReadsThemAfterAPosition` (row counts and a dead letter's SQLSTATE, no values); `scn~log-apply.buffered-batch-applier-records-a-write-that-changed-no-row~1` in `GatewayCucumberIT` | Verified |
| An asynchronous `UPDATE` of a row that another write changed first shows a row count of 0 in its outcome, and is logged with the warning code; the batch's counter is the number of such writes | `scn~log-apply.buffered-batch-applier-records-a-write-that-changed-no-row~1` (outcomes 1 and 0, the metric grew by 1); `scn~domain-unchanged-write_names-the-statements-that-changed-no-row~1`, `…_ignores-a-transaction-that-changed-rows~1`, `…_ignores-a-dead-letter~1` (`W-SGC-132`); `apply_batch.unchanged_writes` in `PostgresqlLogApplierIT` | Verified |
| A leader that stopped between the apply commit and its outcome entry, or whose proposal failed, carries the missing outcomes in its next applied entry, once (N2) | `BufferedBatchApplierUseCaseTest.carriesTheOutcomesOfALostReportInTheNextReport` (the group's applied position lags, the next entry carries both commits); `PostgresqlLogApplierIT` reads the kept outcomes after a position; once: the row below. A leader change itself is not run against PostgreSQL: the next leader reads the same `apply_batch` after the group's applied position | Verified |
| The group's state keeps at most the outcomes of the last 100,000 transactions, also across a snapshot (N3) | `BufferedWriteLogPositionsTest.keepsTheOutcomesOfTheLastTransactionsOnlyAndReadsAnEntryWithoutOutcomes` (100,001 outcomes, the first dropped); the snapshot round trip in the test of the first row | Verified |
| A peer that applies one applied entry twice, or an older one after a newer, records each outcome once; a test resends it (N4) | `BufferedWriteLogPositionsTest.recordsEachOutcomeOnceOnEveryPeerWhateverEntryCarriesItAndKeepsItInTheSnapshot` (entries second, first, second: the same outcomes as first, second) | Verified |
| The metric `sgc.gateway.apply.unchanged-writes` counts the writes that changed no row, and the user guide shows how to find them by key (P1) | `MicrometerApplyMetricsTest.countsTheStatementsOfAppliedTransactionsThatChangedNoRow` (a dead letter counts none); `doc/user-guide/README.md`, "The apply of the write log" | Verified |

Checks: `scripts/local-ci.sh --affected` under `guarded-run` (6G cap, lowest free memory 4.1 GiB) passed in about 9.5 minutes: 754 gateway, 178, 163, and 76 unit and integration tests of the touched modules, coverage 91.3% of the 10 changed classes, Grype clean; its one project warning, a dangling Javadoc in `PostgresqlLogApplier`, is fixed. The trace finds no defects.

## Trace Targets

* dsn~batched-apply-isolates-a-failing-transaction~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, this issue, `show-the-outcome-of-an-asynchronous-transaction`, GH-84 (the remembered keys'
window), ADR-149, ADR-210, ADR-211, `LogApplier` (`MemberApplied` keeps one sum of changed rows per transaction),
`PostgresqlLogApplier` (`apply_batch`, one row per commit), `BufferedBatchApplierUseCase`,
`ObjectStorageLoggedAsynchronousWrites.applied` (the `buffered-write-applied` entry, proposed after each commit; a
failed proposal is "reported with the next batch"), `BufferedWriteLogPositions`, and the reference project's GH-267
(outcome entries, kept outcomes, G1 to G5).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion has a scenario of `buffered-batch-applier` or a unit test in the Tasks; ADR-210 gets the outcome entry (N1) | |
| trace-targets-exist | REQUIRED | PASS | ADR-210, `req~apply-buffered-writes-in-batches~2` and its `buffered-batch-applier` scenarios exist | |
| dependencies-done | REQUIRED | PASS | `buffer-asynchronous-writes-of-a-schema-in-the-gateway` is done | |
| open-questions-resolved | REQUIRED | PASS | N1 to N4 and P1 confirmed on 2026-12-18 | |
| scope-stays-in-bounds | FLAG | PASS | answering the client stays in `show-the-outcome-of-an-asynchronous-transaction` | |
| failure-paths-tested | FLAG | PASS | a failed proposal and a stopped leader (N2), redelivery (N4) | |
| scales-without-architecture-change | FLAG | PASS | the window of 100,000 transactions (N3) | |
| events-stay-the-source-of-truth | FLAG | PASS | the outcomes are entries of the instance group, the same on every peer | |
| built-as-the-gateways-own-client | FLAG | PASS | nothing new outside the apply schema and the instance group | |

Findings of the merge review of GH-84 (2026-12-18), confirmed by the maintainer the same day ("confirm all") and written into the Design:

* **N1 (one entry per commit, the one that exists):** the outcomes ride on the `buffered-write-applied` entry, which
  the leader already proposes once per apply commit and which already wakes nothing and counts for no lag (the reference
  project's G1 holds without a new kind); ADR-210 gets the decision.
* **N2 (no lost outcome, after the reference project's G5):** `MemberApplied` gets a row count per statement, and
  `apply_batch` keeps the commit's outcomes (positions, transaction IDs, keys, row counts per statement, dead letters'
  SQLSTATE) in a column of the same commit; an applied entry carries the outcomes of every commit after the group's
  applied position, so a failed proposal or a leader that stopped after its commit loses nothing, and the next
  entry carries them once. Unlike the reference project, asynchronous outcomes are kept too: here they are the signal.
* **N3 (bounded):** the group's state keeps the outcomes of the last 100,000 transactions per instance group, as the
  remembered keys; older outcomes stay in `apply_batch`, and `show-the-outcome-of-an-asynchronous-transaction`
  answers a key outside the window with its state from the write log and without row counts.
* **N4 (redelivery, ADR-115 to ADR-118):** a peer that applies one applied entry twice, or an older one after a newer,
  records each outcome once; a test resends it.
* **P1 (product discovery):** the operator's signal is a metric, `sgc.gateway.apply.unchanged-writes` per reference and
  schema, beside the `apply_batch` column and the `W-SGC-` line, one line per transaction naming its statements that
  changed no row; the user guide shows the query that finds them by key.

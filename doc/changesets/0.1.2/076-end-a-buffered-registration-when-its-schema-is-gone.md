# GH-76 End a Buffered Registration When Its Schema Is Gone

**Milestone:** OS-1

## Goal

A schema is registered as buffered at its first asynchronous write (ADR-149, ADR-173), but nothing ends the
registration when the DBA drops the schema or revokes the apply login's writes on it: the registration stays, is
listed, and its write log keeps waiting for an apply that cannot succeed (G5 of the gap review of
`remove-pass-through-declarations-and-require-an-existing-schema`, maintainer, 2026-12-16).

## Design (gap review confirmed by the maintainer, 2026-12-16)

* The leader's apply finds a registered schema that no longer exists, or that the apply login may no longer use, by
  the catalog in the apply login's own session (a write to a dropped schema fails with `42P01`, like a dropped table), and ends its registration only when its log holds no unapplied transaction; otherwise the unapplied
  transactions become dead letters first, so nothing is lost silently.
* A `42501` at apply ends a registration only when the catalog confirms that the apply login lost `USAGE` on the
  schema; a revoke on one table, or a short revoke the DBA undoes, leaves the registration and only dead-letters the
  refused transaction (G2).
* The end is conditional: only when the applied position equals the log's last position, read again after the
  database's answer, and the registration's row is deleted with its audit row in one transaction of the configuration
  database, only while it is still `BUFFERED` on that reference. A transaction another instance appended meanwhile, from a snapshot up to one refresh interval
  old, keeps the registration; a later asynchronous write registers the schema again and continues the same log's
  positions, so positions and idempotency keys never repeat (G3).
* The warning is `W-SGC-119` with a mitigation (G4).
* Ending a registration writes its audit row (`BUFFERED -> -`, by the gateway) and a warning with an error code and a
  mitigation; a later asynchronous write registers the schema again as at its first write.
* The write log's batches of an ended registration follow the retention of `sgc.gateway.buffer.retention`.

## Dependencies

* `buffer-asynchronous-writes-of-a-schema-in-the-gateway` (GH-70)
* `remove-pass-through-declarations-and-require-an-existing-schema` (the listing of registrations)

## Demo Slice (Rewind Bank)

Dana drops the schema `card_feed` after its last authorization was applied; the gateway ends its registration, and
`SHOW GATEWAY SCHEMAS` no longer lists it.

## Acceptance Criteria

* A registered schema the DBA dropped, or whose writes the apply login lost, is no longer registered once its log is
  applied or dead-lettered; the audit and a warning with an error code name it; nothing unapplied is dropped.
* A later asynchronous write on a schema of the same name registers it again.
* Every instance sees the ended registration within the configuration refresh interval (ADR-52).
* A revoke on one table of a registered schema keeps its registration; only the refused transaction is a dead letter.
* A transaction appended while the registration ends is applied, never lost; a registration again continues the log's
  positions.
* The Cucumber cleanup ends the registrations of the schemas it drops, so no scenario's apply waits behind another
  scenario's dead letters (G5).

## Tasks

- [x] Raise `req~apply-buffered-writes-in-batches` to `~2` and specify the scenarios of the registration's end with the
  buffered batch applier (G1).
- [x] Write the check at apply, the end of the registration with its audit row, and the warning.
- [x] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* dsn~schemas-declared-only-with-sql~1
* dsn~buffered-asynchronous-writes~1
* req~apply-buffered-writes-in-batches~2 (new version, G1)

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| A registered schema the DBA dropped, or whose writes the apply login lost, is no longer registered once its log is applied or dead-lettered; the audit and a warning name it; nothing unapplied is dropped | `scn~log-apply.buffered-batch-applier-ends-the-registration-of-a-dropped-schema~1` (audit row "BUFFERED -> - by gateway apply", the next write refused as on a schema never registered) and `-dead-letters-what-is-unapplied-before-a-registration-ends~1` (deposits 31 and 32 dead letters with `42P01` first); `scn~domain-buffered-registration-end_*` (3 scenarios, `W-SGC-119`); `BufferedBatchApplierUseCaseTest.endsTheRegistrationOfASchemaTheApplyLoginCannotUseOnceItsLogIsApplied`; `PostgresqlLogApplierIT.answersWhichSchemasTheApplyLoginMayStillUseAndADroppedOneIsNotAmongThem`; GatewayCucumberIT, 2026-12-16 | Verified |
| A later asynchronous write on a schema of the same name registers it again | `scn~log-apply.buffered-batch-applier-registers-a-dropped-schema-again-at-its-next-write~1` (row 34 applied, so the log continued past the applied position; audit "- -> BUFFERED") | Verified |
| Every instance sees the ended registration within the configuration refresh interval | the end deletes the row of `sgc_gateway_schema`, which every instance reads through its snapshot (`dsn~route-by-a-snapshot-of-the-schema-configurations~1`); `JdbcSchemaConfigurationsTest.listsTheBufferedRegistrationsByReferenceAndEndsOneWithItsAuditRow` (this instance reads again at once) | Verified |
| A revoke on one table keeps the registration; only the refused transaction is a dead letter | `scn~log-apply.buffered-batch-applier-keeps-the-registration-when-one-table-is-refused~1` (fee 33 dead letter `42501`, no audit row by `gateway apply` for 2 s) | Verified |
| A transaction appended while the registration ends is applied, never lost; a registration again continues the log's positions | `BufferedBatchApplierUseCaseTest.keepsTheRegistrationWhenATransactionArrivesWhileTheDatabaseIsAskedAndAppliesItFirst`; the re-registration scenario above | Verified |
| The Cucumber cleanup ends the registrations of the schemas it drops | `StatementForwarderUseCaseAcceptanceTest.dropTheTellersDatabase` waits up to 5 s for the backlog, drops, and ends the teller schemas' registrations by `test cleanup`; GatewayCucumberIT 145 scenarios in the scoped check, two failures there were scenarios that relied on a registration left by an earlier one, fixed | Verified |

Checks, 2026-12-16: affected unit tests with the coverage gate 90.9% of 8 changed classes; trace without defects in 2135
items; Grype without findings; `GatewayApplicationIT` passed alone, and failed in two of three runs beside the Cucumber
JVM at a load average of 13 (HTTP/2 readiness `503`, then a stream reset), the flakiness of
`steady-the-readiness-and-raft-rejoin-tests`. Security: the apply login asks the catalog only about its own privileges;
no new threat.

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, ADR-149, ADR-173, the two trace targets above,
`doc/design/domain/log-apply/requirements/apply-buffered-writes-in-batches/`,
`doc/changesets/0.1.2/070-buffer-asynchronous-writes-of-a-schema-in-the-gateway.md`,
`doc/changesets/0.1.2/074-remove-pass-through-declarations-and-require-an-existing-schema.md`, the reference project's
apply of its log (a refused transaction is dead-lettered and the apply moves on; no registration ends).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | G1 fixed: `req~apply-buffered-writes-in-batches~2` with four scenarios of the buffered batch applier | |
| trace-targets-exist | REQUIRED | PASS | both `dsn` items exist; the new requirement version is this issue's work | |
| dependencies-done | REQUIRED | PASS | GH-70 and GH-74 implemented | |
| open-questions-resolved | REQUIRED | PASS | G2 to G5 confirmed by the maintainer, 2026-12-16 | |
| scope-stays-in-bounds | FLAG | PASS | | |
| failure-paths-tested | FLAG | PASS | table-level revoke, concurrent append, re-registration are criteria | |
| scales-without-architecture-change | FLAG | PASS | conditional end in one configuration transaction works with several instances (ADR-52) | |
| events-stay-the-source-of-truth | FLAG | PASS | phase 1: plain configuration tables with their audit | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1 (AGENTS.md, "Build order") | |

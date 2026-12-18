# GH-84 Refuse a Resend That Is Not the Same Transaction

**Milestone:** OS-1

## Goal

A client that resends an asynchronous transaction with its idempotency key is answered "already" only when it is the
same transaction; a different change under a used key is refused instead of being lost silently (D1, (handoff of a client library of the gateway, maintainer, 2026-12-17: "confirm all")). Two
instances of a client that change the same aggregate from the same version send the same key, and today the second
change is answered as a resend and never applied.

## Design (proposed, to be confirmed with the maintainer)

* The write log keeps a digest of each transaction's statements and bound values with its idempotency key, in the
  object of its batch; the digest is computed by the gateway at intake, never sent by the client.
* A resend whose digest equals the first one is answered as today, with `W-SGC-96` "already", also after the first
  transaction became a dead letter: a resend is never applied again (D2, (handoff of a client library of the gateway, maintainer, 2026-12-17: "confirm all")).
* A resend whose digest differs is refused with SQLSTATE `22023` and a new `E-SGC-` code that names the key and says
  that the first transaction keeps it; the mitigation says to use a new key for a new change.
* Every instance decides the same, because the digest is read from the write log, not from a local cache (ADR-52).
* **What the digest covers (N1, merge review of GH-82, maintainer, 2026-12-17: "confirm all"):** the statements' SQL text, the bound values in their canonical
  text form (so a value bound in binary by `take-binary-parameters-in-asynchronous-writes` digests as its text), the
  search path, and the session's role; another client that reuses a key is refused instead of learning the first
  transaction's ID from `W-SGC-96`.
* **The refusal reveals nothing (N2):** it names the key only, never the first transaction's ID or its statements.
* **Keys from before the upgrade (N3):** a remembered key without a digest is answered "already", as before; the
  instance group's snapshot of the remembered keys gets a format version.
* **Two instances at once (N4):** the instance group's order decides which of two transactions with the same key and
  different digests is first; the later one is refused.
* **The key window (N5):** the log remembers the last 100,000 keys; a resend after that is applied again, which the
  user guide says; a configurable window stays with `order-buffered-writes-with-producer-sessions-and-deadlines`.
* **Measure it (N6):** a counter of refused resends per schema.
* Moves the decision "A resend must be the same transaction" (C3) out of
  `order-client-transactions-in-partitions-of-their-aggregate-roots`, which keeps a reference to this issue.
* **Security:** the digest is a hash of the client's own values; it is stored next to them and is never logged.

## Dependencies

* `buffer-asynchronous-writes-of-a-schema-in-the-gateway`

## Demo Slice (Rewind Bank)

`payments-feed` resends a lost transfer and is answered "already"; a second node that sends another transfer under the
same key is refused with `22023`.

## Acceptance Criteria

* A resend with the same statements and values is answered with `W-SGC-96` and applied once.
* A resend after its first transaction became a dead letter is answered with `W-SGC-96` and not applied again.
* A resend with the same key and other statements or values is refused with `22023` and the new error code, on every
  instance of the instance group.
* The user guide says to never resend a refused transaction and to use a new key for a new change, and names the key
  window.
* A key reused by another role, and two instances that accept the same key with different digests at once, each have
  a scenario: the later transaction is refused, and nothing reveals the first one.
* A key remembered before the upgrade is answered "already"; the refused resends are counted per schema.

## Tasks

- [x] Write the scenarios of `asynchronous-write-acceptor` (written before the code, not run red on their own).
- [x] Keep the digest in the write log and compare it in the instance group's commit order; unit tests for nulls, empty values, and value boundaries in the digest.
- [x] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected` (verify failed on a stale grant snapshot of an earlier scenario; fixed in the shared Background step, recheck green: 746 gateway unit tests, `GatewayApplicationIT`, 43 scenarios, coverage 94.9% of 8 changed classes, Grype clean), and Sonar in the final pre-merge check; record the acceptance evidence.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| A resend with the same statements and values is answered with `W-SGC-96` and applied once | `scn~write-intake.asynchronous-write-acceptor-applies-a-resend-once~1` in `GatewayCucumberIT`; `scn~domain-remembered-key_answers-the-same-transaction-as-a-resend~1`; `BufferedWriteLogPositionsTest.answersAResendOfALoggedKeyWithTheFirstTransactionAndLogsNothing` | Verified |
| A resend after its first transaction became a dead letter is answered with `W-SGC-96` and not applied again | `scn~write-intake.asynchronous-write-acceptor-answers-a-resend-of-a-dead-letter-once~1` (dead letter `23505`, one dead letter after the resend) | Verified |
| Another transaction under the key is refused with `22023` and the new error code, on every instance | `scn~write-intake.asynchronous-write-acceptor-refuses-another-transaction-under-a-used-key~1` (`E-SGC-131`, the second row never applied); `scn~domain-remembered-key_refuses-another-transaction~1` (statement, value, search path, role); `BufferedWriteLogPositionsTest.refusesAnotherTransactionUnderALoggedKeyOnEveryPeerInCommitOrderAndLogsNothing` (two peers) | Verified |
| The user guide says to never resend a refused transaction, to use a new key, and names the key window | `doc/user-guide/README.md`, "The buffered write log" | Verified |
| A key reused by another role and two instances at once each have a scenario; nothing reveals the first transaction | `scn~domain-remembered-key_refuses-another-transaction~1` (another role), `scn~domain-remembered-key_keeps-the-key-for-the-first-transaction~1`; the acceptance scenario checks that the refusal names no transaction ID | Verified |
| A key remembered before the upgrade is answered "already"; refused resends are counted per schema | `scn~domain-remembered-key_answers-a-key-remembered-without-a-digest-as-a-resend~1`; `BufferedWriteLogPositionsTest.answersAKeyOfASnapshotWithoutDigestsAsAResendAndKeepsTheDigestsOfANewSnapshot`; `IntakeBatchTest.readsTheMetadataOfBatchesWrittenBeforeDigestsWereKept`; `WriteIntakeAsynchronousWritesTest.refusesATransactionUnderAnotherOnesKeyAndCountsIt` (`sgc.gateway.buffer.refused-resends`) | Verified |

## Trace Targets

* dsn~buffered-asynchronous-writes~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, `doc/changesets/0.1.2/070-buffer-asynchronous-writes-of-a-schema-in-the-gateway.md`,
`BufferedWriteLogPositions` (the remembered keys), `WriteIntakeAsynchronousWrites` (`W-SGC-96`),
`order-client-transactions-in-partitions-of-their-aggregate-roots` (C3), the reference project's changesets since
2026-12-14, `doc/design/security/affects_authentication_authorization.md`.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion is a scenario of `asynchronous-write-acceptor` under `dsn~buffered-asynchronous-writes~1` | |
| trace-targets-exist | REQUIRED | PASS | `dsn~buffered-asynchronous-writes~1` exists | |
| dependencies-done | REQUIRED | PASS | GH-70 merged | |
| open-questions-resolved | REQUIRED | PASS | N1 to N6 of the merge review of GH-82 confirmed (maintainer, 2026-12-17) | |
| scope-stays-in-bounds | FLAG | PASS | a configurable key window stays with `order-buffered-writes-with-producer-sessions-and-deadlines` | |
| failure-paths-tested | FLAG | PASS | N4 and a reused key have scenarios in the criteria | |
| scales-without-architecture-change | FLAG | PASS | the digest rides on the remembered keys of the instance group's state | |
| events-stay-the-source-of-truth | FLAG | PASS | the digest is part of the write log's entry | |
| built-as-the-gateways-own-client | FLAG | PASS | no configuration table changes | |

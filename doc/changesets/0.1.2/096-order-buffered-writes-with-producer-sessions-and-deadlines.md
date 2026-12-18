# GH-96 Order Buffered Writes with Producer Sessions and Deadlines

**Milestone:** OS-1

## Goal

Let a client that sends at least once rely on the order and the uniqueness of its asynchronous writes: explicit producer sessions with sequence numbers, an epoch that fences an older producer, and a limit of writes in flight; and let every request carry a deadline after which the gateway does not start it (review of the reference setup, maintainer, 2026-12-08).

## Design (proposed, to be confirmed with the maintainer)

* A producer session is an event-sourced aggregate of the gateway: it opens with an epoch, every write carries the next sequence number, a gap or a repeat is answered as such, and a session with a newer epoch fences the older one.
* A limit of writes in flight per producer session, refused beyond it with a warning code and a mitigation.
* A request deadline: the gateway refuses a write whose deadline has passed before it starts, and says so.
* **The log decides the deadline (A5, handoff of the reference project, maintainer, 2026-12-16):** a deadline is the
  acceptance time plus the timeout, both read from the write log, so every leader, after a change of leader too, decides
  the same; a synchronous write's deadline is a rule of its own, apart from the dead-letter rules.
* **The client's attributes (N1, maintainer, 2026-12-18: "confirm all"):** a producer sends `producer`, `epoch`, `seq`,
  and `deadline` in the existing marker `/* sgc: async key='…' */`, read like `key`.
* **Repeats, gaps, and the idempotency key (N2, maintainer, 2026-12-18: "confirm all"):** a repeated sequence number with
  the same key is a resend and gets the first transaction's answer (GH-84); a repeat with another key, and a gap, are
  refused with an error code of their own that names the expected sequence number.
* **A passed deadline (N3, maintainer, 2026-12-18: "confirm all"):** the apply keeps a write whose deadline passed, by
  the times in the write log (A5), as a dead letter with a code of its own, and `SHOW GATEWAY OUTCOME` (GH-92) shows it.
* **One limit and one state for the group (N4, maintainer, 2026-12-18: "confirm all"):** the in-flight limit counts the
  writes of a producer session in the whole instance group, from the write log's positions, not per instance; the
  sessions are kept in the instance group with a retention, like the remembered keys.

## Dependencies

* `buffer-asynchronous-writes-of-a-schema-in-the-gateway`

## Demo Slice (Rewind Bank)

`payments-feed` resends after a lost answer and is applied once and in order; a second `payments-feed` node with a newer epoch fences the first.

## Acceptance Criteria

* Sequence gaps, repeats, a fenced epoch, the in-flight limit, and a passed deadline each have a scenario and pass.
* A producer's `producer`, `epoch`, `seq`, and `deadline` in the marker are read like `key` (N1).
* A repeat with the same key gets the first transaction's answer; a repeat with another key and a gap are refused with
  their own code, which names the expected sequence number (N2).
* A write whose deadline passed before its apply is a dead letter with its own code, shown by `SHOW GATEWAY OUTCOME`
  (N3).
* The in-flight limit holds for the whole instance group, also with several instances (N4).
* A resend after a lost answer keeps its place in the producer's sequence; that it is applied once comes from its
  idempotency key (`buffer-asynchronous-writes-of-a-schema-in-the-gateway`, G7 of its gap review, 2026-12-14).

## Tasks

- [x] Write the producer session aggregate, the checks, and the tests, with the time travel and replay tests of ADR-95:
  the sessions are state of the instance group, a fold over its committed entries
  (`ProducerSessions`, `BufferedWriteLogPositions`), so the replay of the entries up to one gives that entry's state
  and every peer decides alike (`BufferedWriteLogPositionsTest`); the deadline is decided by `WriteDeadline` at apply.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence
  (scoped check green; Sonar follows in the pre-merge check).

## Trace Targets

* dsn~buffered-asynchronous-writes~1

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| Sequence gaps, repeats, a fenced epoch, the in-flight limit, and a passed deadline each have a scenario and pass | `producer-session-keeper` (6 scenarios) and `deadline-keeper` (2 scenarios) through the gateway, green in the scoped check (185 scenarios, no failure); `dom~producer-sessions~1` and `dom~write-deadline~1` scenarios; replay and time travel of the sessions (ADR-95): `BufferedWriteLogPositionsTest.replaysTheProducerSessionsOfAnyEarlierEntryFromTheCommittedEntries` | Verified |
| A producer's `producer`, `epoch`, `seq`, and `deadline` in the marker are read like `key` (N1) | `scn~domain-write-mode-marker_reads-the-producer-and-the-deadline~1` and the refusal examples of `scn~domain-write-mode-marker_refuses-a-marker-it-cannot-read~1`; `ClientTransactionHeldWritesTest` | Verified |
| A repeat with the same key gets the first answer; a repeat with another key and a gap are refused with their own code, which names the expected sequence number (N2) | `scn~write-intake.producer-session-keeper-answers-a-resend-in-sequence~1`, `-refuses-a-repeat-under-another-key~1` (`22023`, `E-SGC-136`), `-refuses-a-gap~1` (`55000`, `E-SGC-135`), each naming the expected number | Verified |
| A write whose deadline passed before its apply is a dead letter with its own code, shown by `SHOW GATEWAY OUTCOME` (N3) | `scn~log-apply.deadline-keeper-keeps-a-write-past-its-deadline-as-a-dead-letter~1` (`57014`, `W-SGC-139`), `BufferedBatchApplierUseCaseTest`, `PostgresqlLogApplierSessionTest.aMemberTheGatewayDecidedIsKeptAsADeadLetterWithoutRunning` | Verified |
| The in-flight limit holds for the whole instance group, also with several instances (N4) | `scn~write-intake.producer-session-keeper-refuses-a-write-beyond-the-in-flight-limit~1`; `BufferedWriteLogPositionsTest.everyPeerCountsAProducersWritesInFlightForTheWholeGroupAndDecidesAlike` (two instances' batches, two peers, same decisions and state) | Verified |
| A resend after a lost answer keeps its place in the producer's sequence; it is applied once by its key | `scn~write-intake.producer-session-keeper-answers-a-resend-in-sequence~1` (row applied once) | Verified |

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, this issue (with N1 to N4), ADR-149 `dsn~buffered-asynchronous-writes~1` (the write log, the
remembered keys and their digest), `WriteModeMarker` (`dom~write-mode-marker~1`), `req~producer-contract~3` and its
pending scenarios (written for the earlier REST intake), GH-84 and GH-92 (keys, `SHOW GATEWAY OUTCOME`), GH-94 (a bound
per instance multiplies with the instances), and the reference project's plan of producer sessions (not implemented
there: a session named per connection, fencing by a newer epoch, the order across pooled connections left open).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | the criteria belong to `producer-session-keeper` and `deadline-keeper` (B5) | |
| trace-targets-exist | REQUIRED | PASS | ADR-149 | |
| dependencies-done | REQUIRED | PASS | `buffer-asynchronous-writes-of-a-schema-in-the-gateway` is done | |
| open-questions-resolved | REQUIRED | PASS | B1 to B5 confirmed on 2026-12-18 | |
| scope-stays-in-bounds | FLAG | PASS | | |
| failure-paths-tested | FLAG | PASS | gap, repeat, fenced epoch, in-flight limit, passed deadline each get a scenario | |
| scales-without-architecture-change | FLAG | PASS | sessions and the limit live in the instance group (N4) | |
| events-stay-the-source-of-truth | FLAG | PASS | sessions are instance-group entries in the snapshot | |
| built-as-the-gateways-own-client | FLAG | PASS | | |
| contract-derived-before-code | FLAG | PASS | see the contract below | |

**Contract:** a producer session is identified by the role, the `producer` name, and the schema. Its state is
the highest epoch and the last sequence number taken in it, kept in the instance group. A write with a higher epoch
fences the older one and starts its sequence at 1; a write with a lower epoch is refused as fenced; in the current epoch,
the next sequence number is taken, a repeat with the same key is a resend (GH-84), and a repeat with another key or a gap
is refused, naming the expected number; a write beyond the in-flight limit is refused as retryable, and nothing of a
refused write enters the write log. Interruption: a write whose answer was lost is resent with its key and sequence
number, and gets the first answer.

**Questions B1 to B5** (confirmed by the maintainer, 2026-12-18: "confirm all"):

* **B1 (a gap):** a pool sends sequence 18 on one connection before 17 arrives on another: a gap is refused at
  once as retryable (`55000`, a new error code that names the expected number), as Kafka refuses an out-of-order
  sequence; the user guide tells a producer that needs strict order to send it over one connection, and the gateway
  never holds a write back to wait for a missing one.
* **B2 (what a sequence orders):** one sequence per role, `producer`, and schema, because the gateway orders
  only within one schema's write log; a producer writing two schemas keeps two sequences.
* **B3 (the deadline):** `deadline='5 s'` in the marker, relative to the acceptance time in the write log (A5),
  only for asynchronous writes; a synchronous write keeps PostgreSQL's own `statement_timeout`, and its deadline is
  not in this issue.
* **B4 (the in-flight limit):** `sgc.gateway.buffer.producer-max-in-flight`, default `1000` transactions of a
  producer session accepted and not yet applied, counted for the whole group (N4); beyond it, `53400` and a new error
  code, as the backlog limit refuses.
* **B5 (the owners):** a new requirement `req~order-asynchronous-writes-of-a-producer~1` with the use case
  `producer-session-keeper` in write-intake, instead of reviving `req~producer-contract~3`, which describes the earlier
  REST intake; the dead letter of a passed deadline is decided by the apply, so it gets its own requirement and use case
  in logapply (`req~drop-asynchronous-writes-past-their-deadline~1`, `deadline-keeper`).

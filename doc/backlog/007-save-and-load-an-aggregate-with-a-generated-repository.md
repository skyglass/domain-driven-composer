# Save and Load an Aggregate with a Generated Repository

**Milestone:** OS-1

## Goal

Generate a domain repository per aggregate that saves new events, the state, and the outbox in one SQL transaction with an expected version and an idempotency key, and loads the aggregate from its events.

## Design (proposed, to be confirmed with the maintainer)

* The aggregate root records pending events (`AggregateRoot<ID>` of `ddc-model`: `apply(event)`, `pendingEvents()`, `version()`); the developer writes `@EventSourcingHandler` methods such as `on(MoneyDeposited)`, the domain rules stay in the aggregate (ADR-19).
* The expected version is checked by `<aggregate>_stream` (ADR-70, DB-7): a save updates its stream's row from the expected version, or inserts it for a new stream; no row updated or a duplicate stream is a conflict. The stream row's lock serializes saves of one stream, so no `SELECT ... FOR UPDATE` of the state row is needed (gap review G1, maintainer, 2026-12-09).
* `SqlDialect` gains the statements of a save and a load, so no SQL of a database is written outside its plugin (`constr~database-neutral-core~1`): `insertEvent`, `updateStream`, `closeState`, `openState`, `insertOutbox`, `insertIdempotencyKey`, `selectIdempotencyKey`, `selectStream` (G2).
* A hand-written runtime `EventSourcedRepository<A, ID>` in `ddc-client` holds the JDBC, the JSON of payloads (Jackson), and the transaction; the generated `<Aggregate>Repository(DataSource)` extends it and supplies only the dialect's statements, the payload mapping of its events, and its event-sourcing handlers, so no generated repository repeats that code (ADR-2; a new ADR, proposed, then `draft` with this issue) (G3).
* A save closes the state's validity period and opens the next one, inserts its events, outbox rows, and idempotency key, in one transaction (ADR-43, ADR-71).
* `save` returns `SaveResult(version, globalPosition, recordedAt)` (ADR-69); a conflict throws `ConcurrencyConflictException` with both versions; a known idempotency key returns the stored result.
* The expected version is an `ExpectedVersion`: an exact version, `NO_STREAM`, `STREAM_EXISTS`, or `ANY` (ADR-69, E2).
* Every event gets an `event_id` (a UUID derived from the save's idempotency key and the event's index), the key of
  the processed marks of ADR-117; ADR-70 and the dialect's event table gain the column together (E1).
* A declared terminal event ends the stream, and every later save to it is refused (ADR-198, E3).
* `load(id)` reads the stream in version order and replays it into a new root through its event-sourcing handlers; absent when there are no events.
* `AggregateTransactionIT` joins the smoke set of `scripts/affected-tests.py`.
* **Reference reads (C2):** a command may declare the versions of other aggregates it read (`@ReadsAggregate`); the save
  checks them in the same transaction, without a lock, and refuses when one changed, as with the expected version
  (ADR-70); for example, interest credited with a rate whose version changed since it was read.
* **Invariants checked, not only sampled:** the generated aggregate checks its declared invariants after every event it
  applies, in the save and in every replay, and refuses an event that breaks one; a property test runs random sequences
  of commands against each aggregate and checks the invariants and the permitted transitions after each step
  (`contract-derived-before-code`).
* **Refuse, never cut silently:** a value that a column cannot hold without loss (a fraction of a second, a scale, a
  time zone, a text the collation changes) is refused with its error, or a test proves the database keeps it; the
  generated save never rounds or truncates silently.

## Dependencies

* `pass-postgresql-statements-through-with-the-clients-own-login`
* `generate-the-event-state-and-outbox-tables-in-the-dialect-of-a-plugin`

## Demo Slice (Rewind Bank)

`@integration`: `save-every-change-as-events` and `manage-accounts` pass directly on PostgreSQL, in `ddc-demo` standing
in for `bank-app` (`run-the-first-orientation-scenario-with-rewind-bank`), and the same saves through the gateway with
the bank's own login (moved here from `pass-postgresql-statements-through-with-the-clients-own-login`, G1, maintainer,
2026-12-09).

## Acceptance Criteria

* The scenarios of `aggregate-saver` and `aggregate-loader` pass against PostgreSQL.
* A save is all or nothing (ADR-43): Rewind Bank's `Withdraw`, which records `MoneyWithdrawn` and `FeeCharged`, fails
  on the fee's insert and leaves no event, no change of state or version, no outbox row, and no idempotency key, and
  its retry with the same key takes effect once (G4; a failed transfer between two accounts moves to
  `coordinate-aggregates-with-process-managers-that-are-safe-to-replay`).
* `AggregateTransactionIT` passes directly against PostgreSQL and through the gateway (G1, maintainer, 2026-12-09).
* Two concurrent "open account" commands with `NO_STREAM`: one opens the account, the other is refused (E2).
* A deposit into a closed Rewind Bank account is refused with an error code and a mitigation (ADR-198, E3).
* Every stored event has its `event_id`, and a resent save stores no event twice (E1).
* The demo slice works at its test level, and its scenarios are no longer `@pending`.

## Tasks

- [ ] Write `AggregateRoot`, the dialect's save and load statements, `EventSourcedRepository`, and the repository
      generator; write the ADR of the runtime repository.
- [ ] Add `FeeCharged` to Rewind Bank's `Withdraw` (model and event storming).
- [ ] Write `AggregateTransactionIT` (smoke set).
- [ ] Add `event_id` to ADR-70 and the dialect's event table, the expected-version modes, and the terminal event.
- [ ] Promote ADR-43, ADR-69, ADR-71, ADR-198 to `draft`.
- [ ] Add `AggregateTransactionIT` to the smoke set.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* req~save-an-aggregate-with-a-generated-repository~1
* req~load-an-aggregate-from-its-events~1
* dsn~save-answer~1
* dsn~state-in-the-events-transaction~1
* dsn~generated-repositories-extend-a-runtime-repository~1
* dsn~ended-streams-refuse-appends~1


## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, `doc/design/domain/composition/requirements/save-an-aggregate-with-a-generated-repository/`
and `load-an-aggregate-from-its-events/` (requirements and scenarios), `doc/design/domain/composition/model.md`,
`doc/design/architecture_decisions.md` (ADR-2, ADR-43, ADR-69, ADR-70, ADR-71, ADR-72, ADR-81, ADR-176),
`doc/design/database_issues.md` (DB-7), `doc/demo/rewind-bank/model.md` and its scenarios `save-every-change-as-events`
and `manage-accounts`, the GH-21 changeset, and the composer and dialect code.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | `aggregate-saver`'s four scenarios, the all-or-nothing save included, cover the save; `aggregate-loader`'s two the load; `AggregateTransactionIT` and the demo slice the rest | |
| trace-targets-exist | REQUIRED | PASS | `req~save-an-aggregate-with-a-generated-repository~1`, `req~load-an-aggregate-from-its-events~1`, ADR-69, ADR-71, ADR-176 exist | |
| dependencies-done | REQUIRED | PASS | GH-21 merged | |
| open-questions-resolved | REQUIRED | PASS | `open_issues.md` is empty; G1 to G5 confirmed | |
| scope-stays-in-bounds | FLAG | PASS | the demo slice runs directly on PostgreSQL in `ddc-demo`; the gateway path stays with its own issue | |
| failure-paths-tested | FLAG | PASS | conflict, repeated key, absent aggregate, and the failed save that leaves nothing behind | |
| scales-without-architecture-change | FLAG | PASS | the stream row locks one stream only; saves of different aggregates never wait for each other | |
| events-stay-the-source-of-truth | FLAG | PASS | the state is written in the events' transaction and a load replays the events | |
| built-as-the-gateways-own-client | FLAG | PASS | the repository is what the gateway's own aggregates will use (ADR-77) | |

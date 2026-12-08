# Save and Load an Aggregate with a Generated Repository

**Milestone:** OS-1

## Goal

Generate a domain repository per aggregate that saves new events, the state, and the outbox in one SQL transaction with an expected version and an idempotency key, and loads the aggregate from its events.

## Design (proposed, to be confirmed with the maintainer)

* The aggregate root records pending events (`AggregateRoot<ID>` of `ddc-model`: `apply(event)`, `pendingEvents()`, `version()`); the developer writes `@EventSourcingHandler` methods such as `on(MoneyDeposited)`, the domain rules stay in the aggregate (ADR-19).
* The generated `<Aggregate>Repository(DataSource)` builds its statements with the dialect at build time: `INSERT` events (expected version checked by the primary key `(stream_id, version)` and `SELECT ... FOR UPDATE` of the state row), close and open the state's validity period, `INSERT` outbox rows, in one transaction (ADR-43, ADR-71).
* `save` returns `SaveResult(version, globalPosition, recordedAt)` (ADR-69); a conflict throws `ConcurrencyConflictException` with both versions; a known idempotency key returns the stored result.
* `load(id)` reads the stream in version order and replays it into a new root through its event-sourcing handlers; absent when there are no events.
* `ddc-client` gets the `CommandGateway`: it loads the target aggregate, runs its command handler, and saves it (ADR-81).
* `AggregateTransactionIT` joins the smoke set of `scripts/affected-tests.py`.

## Dependencies

* `generate-the-event-state-and-outbox-tables-in-the-dialect-of-a-plugin`
* `pass-postgresql-statements-through-with-the-clients-own-login`

## Demo Slice (Rewind Bank)

`@integration`: `save-every-change-as-events` and `manage-accounts` pass on PostgreSQL. `@component`: `bank-app` saves
through the gateway with its own login (moved from `pass-postgresql-statements-through-with-the-clients-own-login`,
maintainer, 2026-12-08).

## Acceptance Criteria

* The scenarios of `aggregate-saver` and `aggregate-loader` pass against PostgreSQL.
* A save is all or nothing (ADR-43): Rewind Bank's `WithdrawMoney`, which records `MoneyWithdrawn` and `FeeCharged`,
  fails on the fee's insert and leaves no event, no change of state or version, no outbox row, and no idempotency key,
  and its retry with the same key takes effect once; a transfer between two of Anna's accounts that fails on the credit
  leaves the debited account unchanged (ADR-105).
* `AggregateTransactionIT` passes directly against PostgreSQL and through the gateway.
* The demo slice works at its test level, and its scenarios are no longer `@pending`.

## Tasks

- [ ] Write `AggregateRoot` and the repository generator.
- [ ] Write `AggregateTransactionIT` (smoke set).
- [ ] Promote ADR-43, ADR-69, ADR-71 to `draft`.
- [ ] Add `AggregateTransactionIT` to the smoke set.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~save-an-aggregate-with-a-generated-repository~1
* req~load-an-aggregate-from-its-events~1
* dsn~save-answer~1
* dsn~state-in-the-events-transaction~1

## Planning Audit

Overall: PENDING

Sources read: none yet; the first workflow step of this issue completes the audit.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PENDING | | |
| trace-targets-exist | REQUIRED | PENDING | | |
| dependencies-done | REQUIRED | PENDING | | |
| open-questions-resolved | REQUIRED | PENDING | | |
| scope-stays-in-bounds | FLAG | PENDING | | |
| failure-paths-tested | FLAG | PENDING | | |
| scales-without-architecture-change | FLAG | PENDING | | |
| events-stay-the-source-of-truth | FLAG | PENDING | | |
| built-as-the-gateways-own-client | FLAG | PENDING | | |

# Log Operations Context Model

Bounded context of the `operations` module (spec capability
`log-operations`). Status: specified; the implementation
follows in `implement-log-operations-use-cases` and the observability
issues. See the [Context Map](../context_map.md) for its relationships.

## Purpose and Module API

Lets operators observe the log and the apply of every target, and lets
administrators repair it: view the log status and the apply history, skip
a failed log transaction, and measure the service objectives.

* Inbound: `GET /api/v1/log/status` and `GET /api/v1/log/applies` (role
  `DDC_GATEWAY_OPERATOR`), `POST /api/v1/admin/targets/{targetId}:skip` (role
  `DDC_GATEWAY_OPERATOR`, a design decision), `GET /api/v1/service-information` (roles
  `DDC_GATEWAY_PRODUCER`, `DDC_GATEWAY_OPERATOR`, and `DDC_GATEWAY_AUDITOR`), the
  operator UI.
* Outbound to the build: the product version reader
  (`ProductVersionReader.read()`), implemented by the build info product
  version reader.
* Outbound: the log head and `TransactionLogApi.appendSkip` (customer /
  supplier), the target state of log apply and its domain events
  (conformist).

## Aggregates, Entities, and Value Objects

* **LOG_STATUS** (read model, computed on request): the log head and, per
  target, applied position, lag, oldest unapplied age, applying instance, and
  state.
* **APPLY_HISTORY_ENTRY** (read model, projection): newest-first apply
  runs, halts, and skips, without SQL text or parameters.
* **Administration operation** (aggregate root, planned): a durable,
  audited administrator action with an idempotency key, status, progress,
  and outcome.
* **Job** (aggregate root, planned): stored configuration of recurring work with a `kind` and an optional schedule; administrators configure
  it, and operators may run it.
* **Job execution** (entity of the job, planned): one run or skipped slot, with a snapshot of the configuration; only the system creates it.
* **Service information** (read model, computed on request): the product
  version and the API version of one service instance
  (`req~view-service-information~1`).
* **Table check** and **Table repair** (planned, a design decision, a design decision): a comparison of a database's logged tables with
  the reference's through check entries, at the moments a database becomes trusted, and the repair of a blocked table
  through a repair entry for its subscription.
* **Service objective** (value object): a deployment profile's target for
  acknowledgement latency, availability, failover recovery, or freshness.

## Invariants

* The log status is the same on every instance (`req~view-log-status~1`).
* The apply history never contains SQL text, parameters, or row values
  (`req~view-apply-history~1`, `req~protect-log-data-at-rest~1`), and it is
  rebuildable from apply runs and logged skip entries; projection
  updates are idempotent by their source key.
* A skip is accepted only for a halted target and becomes a skip entry in
  the log (`req~skip-failed-log-entry~2`).
* Deliberate outcomes (admission `429`, no-quorum `503`, planned
  maintenance) do not count as outages in the service objectives
  (`req~service-level-objectives~1`).

## Lifecycle

* Skip: requested → rejected (`409` when the target is not halted, `403`
  without the admin role) or appended as a skip entry (`200`).
* Administration operation: accepted → running → succeeded, failed, or
  canceled before its irreversible boundary; `done` follows from the terminal states, and a terminal operation is removed at
  its expiry time.

## Domain Events

* Published: `LogTransactionSkipped`, after the skip entry is appended; planned, `TableChecked` after a check's
  results are compared, and `TableRepaired` after a repaired table is proven equal.
* Consumed: `LogTransactionsApplied`, `ApplyRunFailed`, `LogApplyHalted`,
  and `LogTransactionSkipped` for the apply history.

## Commands

Every command of the context's EventStorming diagrams, with the actor that issues it, the aggregate
it changes, the published events it leads to, and the failures it ends in.
`CommandArchitectureTest` keeps this table, the diagrams in [use cases](use_cases.md), the
[actors](../actors.md), the published events, and the code the same.

| Command | Issued by | Use case | Aggregate | Events | Fails with |
|---|---|---|---|---|---|
| `SkipFailedLogEntry` | Administrator | `failed-log-entry-skipper` | `LOG_TRANSACTION` | `LogTransactionSkipped` | `TargetNotHalted`, `AccessDenied` |
| `CheckTableThroughTheLog` | Service instance | `table-difference-finder` | `LOG_TRANSACTION` | `TableChecked` | — |
| `RepairDivergentRows` | Service instance | `divergent-row-repairer` | `LOG_TRANSACTION` | `TableRepaired` | — |

## Policies

None: operations publishes the transaction log's events to Spring (`SpringJournalEventPublisher`) and reacts to none of them.

## Code Mapping

`DomainModelSynchronizationArchitectureTest` compares this table with the code (ADR-18). The backlog issue that implements an element adds its row.

| Model element | Java type | Status | Attributes outside the type |
|---------------|-----------|--------|-----------------------------|

## Specifications and Requirements

* Requirements and the scenarios that prove them: [feature](feature.md) (`feat~log-operations~1`).
* Use cases, actors, and their scenarios: [use cases](use_cases.md).

## Glossary, Entity Model, and Use Cases

* [Glossary](glossary.md): the ubiquitous language of this context.
* [Entity Model](entity_model_relationship.md): its ER diagram and entity
  attributes.
* [Use Cases](use_cases.md): its use cases with their EventStorming
  diagrams and specifications.

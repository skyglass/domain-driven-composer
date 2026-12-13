# Log Operations Entity Model

The entities of the log operations bounded context ([model](model.md)); the aggregate boundaries of all contexts and the references between them are in the global [Entity Model](../entity_model_relationship.md).

## Aggregate Boundaries

```mermaid
flowchart LR
    subgraph operations_module["operations"]
        direction TB
        LOG_STATUS["LOG_STATUS<br/>Read Model"]
        APPLY_HISTORY_ENTRY["APPLY_HISTORY_ENTRY<br/>Read Model (Projection)"]
    end
```

## Entities

`LOG_STATUS` and `APPLY_HISTORY_ENTRY` are read models: the status is computed on request, the history is a projection of domain events.

```mermaid
erDiagram
    APPLY_HISTORY_ENTRY {
        uuid entry_id PK
        varchar entry_type
        varchar target_id
        bigint from_position
        bigint to_position
        int transaction_count
        varchar outcome
        varchar failure_category
        varchar actor
        timestamp occurred_at
    }
```

### LOG_STATUS

Read model computed on request from `txlog` and `apply`.

| Attribute | Description | Data Type | Validation Rules |
|-----------|-------------|-----------|------------------|
| head_position | Log head | Long | Same on every instance |
| targets[].applied_position | Applied position per target | Long | From the last successful run |
| targets[].lag | `head_position - applied_position` | Long | ≥ 0 |
| targets[].oldest_unapplied_age | Age of the oldest unapplied entry | Duration / null | Null when caught up |
| targets[].applying_instance | The apply master | String / null | Null while no leader is known |
| targets[].state | `APPLYING` or `HALTED` with position, category, error code | Value object | From `APPLY_TARGET` |

### APPLY_HISTORY_ENTRY

Projection maintained from `LogTransactionsApplied`, `ApplyRunFailed`,
`LogApplyHalted`, and `LogTransactionSkipped`. It is rebuildable from
`APPLY_RUN` by `run_id` and logged skip entries by journal position;
event-publication retention never limits that rebuild.

| Attribute | Description | Data Type | Validation Rules |
|-----------|-------------|-----------|------------------|
| entry_type | Kind of entry | Enum (`RUN`, `HALT`, `SKIP`) | Required |
| target_id | Target; for `SKIP` the halted target that triggered it | String | The skip itself applies to every target |
| from_position, to_position | Positions concerned | Long | Required |
| outcome | Outcome | String | Required |
| actor | Administrator for skips | String / null | For `SKIP` |
| occurred_at | Event time | Timestamp | Sort key, newest first |
| source_key | `run_id` or skip journal position | String | Unique; makes projection updates idempotent |

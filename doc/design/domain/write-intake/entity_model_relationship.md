# Write Intake Entity Model

The entities of the write intake bounded context ([model](model.md)); the aggregate boundaries of all contexts and the references between them are in the global [Entity Model](../entity_model_relationship.md).

## Aggregate Boundaries

```mermaid
flowchart LR
    subgraph intake_module["intake"]
        direction TB
        WRITE_STATEMENT["WRITE_STATEMENT<br/>Per-Request Command"]
        CLASSIFICATION["CLASSIFICATION<br/>Value Object (route + statement class + non-deterministic functions)"]
        TRANSACTION_PARTITION["TRANSACTION_PARTITION_VALUE<br/>Ordered tuple or null"]
        PARTITION_ROUTING["PARTITION_ROUTING<br/>Value Object (version + switch position)"]
        WRITE_STATEMENT --> CLASSIFICATION
        WRITE_STATEMENT --> TRANSACTION_PARTITION
        WRITE_STATEMENT --> PARTITION_ROUTING
    end
    subgraph buffer_intake["writeintake: asynchronous writes"]
        direction TB
        MARKER["WRITE_MODE_MARKER<br/>Value Object (async or sync + idempotency key)"]
        ASYNC_TX["ASYNCHRONOUS_TRANSACTION<br/>Value Object (writes + parameters + search_path + key)"]
        ACCEPTANCE["BUFFER_ACCEPTANCE<br/>Value Object (transaction ID, resend)"]
        WRITE_LOG[("BUFFERED_WRITE_LOG<br/>Port: object storage + instance group")]
        MARKER --> ASYNC_TX
        ASYNC_TX -- "appended to" --> WRITE_LOG
        WRITE_LOG -- "answers" --> ACCEPTANCE
    end
```

The diagram answers where partition resolution belongs during statement intake:
each transient `WRITE_STATEMENT` is classified and has one transient
`TRANSACTION_PARTITION_VALUE` and `PARTITION_ROUTING`. The partition value is
an ordered tuple or `null`; it does not persist independently, and `null`
selects the transaction log's global path. Partition routing is a cached
committed-metadata view: it supplies the version and switch position but
never becomes local configuration. The requirement and model define the
resolution rule; this view intentionally does not show the transaction log's
durable partition-change entry.

## Entities

`WRITE_STATEMENT` is a per-request command and is never persisted as such; only the log transaction derived from it survives the request.

### WRITE_STATEMENT

Per-request command in `intake`; never persisted as such.

| Attribute | Description | Data Type | Validation Rules |
|-----------|-------------|-----------|------------------|
| statements | Submitted SQL statements with typed parameters | List | 1..n; size-limited by configuration |
| session_context | Default schema and result-affecting session parameters | Value object | Unset parameters take service-configured fixed values |
| producer | Authenticated producer client ID | String | Taken from the token, never from the request body |
| classification | Classifier result per statement and per transaction | Route (`JOURNAL`, `DELEGATE`, `REJECT`), statement class (glossary), non-deterministic functions, and rejection reason | Only `BATCHABLE` and `ORDERED` are logged; only a rejected statement has a reason |

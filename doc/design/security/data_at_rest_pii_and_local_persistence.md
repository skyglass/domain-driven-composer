# Data at Rest, PII, and Local Persistence

Yes. The configuration database, the transaction logs in object storage, the write log of asynchronous writes in object storage (each client transaction's SQL with its parameter values, until it is applied and its retention ends), the apply schema's dead letters in the reference database (a transaction PostgreSQL refused at apply, with its writes and values, until the DBA removes it; the table `apply_batch` beside it holds only counts and positions), and the clients' event tables hold data at rest, personal data among it. The gateway's log and the notice `W-SGC-97` name a dead letter's transaction ID, never its values. A gateway alone may keep its object storage in a local directory (`sgc.gateway.object-storage.directory`), on a volume the operator protects like the database's.

## Main Threats

### A Replicated Transaction Is Altered
`thrt~a-replicated-transaction-is-altered~1`

A transaction changed in the transaction log, in object storage, or on its way to a subscriber would be applied as if it were the original. Threat model: row T7.

Status: proposed

Covers:
- `req~verify-every-replicated-transaction-by-its-checksum~1`

Needs: dsn

### Others Than the Gateway Use Its Bucket
`thrt~others-than-the-gateway-use-its-bucket~1`

A bucket that other accounts or applications may read or write would show them the objects the gateway keeps, and let
them change or delete the transaction logs built on it. Threat model: row T14.

Status: proposed

Covers:
- `constr~event-sourcing-integrity~1`

Needs: dsn

## Required Controls

* let personal data be forgotten (`constr~personal-data-can-be-forgotten~1`)
* list every place that writes a file (`CustomerDataInventoryArchitectureTest`)

## Mitigations

| Threat | Decisions |
|---|---|
| `thrt~a-replicated-transaction-is-altered~1` | ADR-80 `dsn~chained-transaction-checksum~1` |
| `thrt~others-than-the-gateway-use-its-bucket~1` | ADR-155 `dsn~object-storage-behind-one-port~1`: credentials per deployment from secret references, a bucket policy that grants only the gateway, objects never overwritten, Amazon S3's default encryption at rest |

## Residual Risk and Open Threats

* Open: the threats of data at rest (`write-the-threat-model`, `forget-personal-data-in-an-append-only-log`).

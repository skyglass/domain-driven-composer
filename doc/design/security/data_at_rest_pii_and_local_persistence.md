# Data at Rest, PII, and Local Persistence

Yes. The configuration database, the transaction logs in object storage, and the clients' event tables hold data at rest, personal data among it.

## Main Threats

### A Replicated Transaction Is Altered
`thrt~a-replicated-transaction-is-altered~1`

A transaction changed in the transaction log, in object storage, or on its way to a subscriber would be applied as if it were the original. Threat model: row T7.

Status: proposed

Covers:
- `req~verify-every-replicated-transaction-by-its-checksum~1`

Needs: dsn

## Required Controls

* let personal data be forgotten (`constr~personal-data-can-be-forgotten~1`)
* list every place that writes a file (`CustomerDataInventoryArchitectureTest`)

## Mitigations

| Threat | Decisions |
|---|---|
| `thrt~a-replicated-transaction-is-altered~1` | ADR-80 `dsn~chained-transaction-checksum~1` |

## Residual Risk and Open Threats

* Open: the threats of data at rest (`write-the-threat-model`, `forget-personal-data-in-an-append-only-log`).

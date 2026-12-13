# Transaction Log Use Cases

The use cases of the transaction log bounded context ([model](model.md)), with their actors. Their scenarios are filed under the requirements they prove, listed in [feature.md](feature.md).

| Bounded context (module) | Activity | Use case | Actor |
|---|---|---|---|
| [Transaction Log](model.md) (`transaction-log`) | `transaction-log` | `durable-log-appender` | see its item |
| [Transaction Log](model.md) (`transaction-log`) | `transaction-log` | `migration-marker-appender` | see its item |
| [Transaction Log](model.md) (`transaction-log`) | `transaction-log` | `migration-script-storer` | see its item |
| [Transaction Log](model.md) (`transaction-log`) | `transaction-log` | `acknowledgement-order-keeper` | see its item |
| [Transaction Log](model.md) (`transaction-log`) | `transaction-log` | `log-entry-formatter` | see its item |
| [Transaction Log](model.md) (`transaction-log`) | `transaction-log` | `session-value-applier` | see its item |
| [Transaction Log](model.md) (`transaction-log`) | `transaction-log` | `session-value-checker` | see its item |

## Use Case Items

Every use case is an OpenFastTrace item (`uc~`): it covers its actors, and its scenarios cover it together with the requirement they prove; the process it runs comes with its backlog issue.

### durable-log-appender

`uc~write-intake.durable-log-appender~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### migration-marker-appender

`uc~transaction-log.migration-marker-appender~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### migration-script-storer

`uc~transaction-log.migration-script-storer~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### acknowledgement-order-keeper

`uc~write-intake.acknowledgement-order-keeper~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### log-entry-formatter

`uc~write-intake.log-entry-formatter~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### session-value-applier

`uc~log-apply.session-value-applier~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### session-value-checker

`uc~write-intake.session-value-checker~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### log-data-encryptor

`uc~transaction-log.log-data-encryptor~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn


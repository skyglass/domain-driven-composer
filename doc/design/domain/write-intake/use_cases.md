# Write Intake Use Cases

The use cases of the write intake bounded context ([model](model.md)), with their actors. Their scenarios are filed under the requirements they prove, listed in [feature.md](feature.md).

| Bounded context (module) | Activity | Use case | Actor |
|---|---|---|---|
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `non-deterministic-statement-acceptor` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `row-naming-write-checker` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `provisioning-only-access-guard` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `replicable-schema-declarer` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `hidden-non-determinism-detector` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `reference-executor` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `intake-validator` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `asynchronous-write-acceptor` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `partition-change-marker-appender` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `partition-change-write-router` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `partition-column-declarer` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `producer-contract-keeper` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `producer-session-keeper` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `write-mode-dispatcher` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `transaction-partition-resolver` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `conflicting-write-retrier` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `ddl-applier` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `ddl-checker` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `migration-hold-lifter` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `migration-write-holder` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `reference-migration-runner` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `partitioning-checker` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `statement-support-checker` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `reference-result-forwarder` | see its item |
| [Write Intake](model.md) (`write-intake`) | `write-intake` | `write-submitter` | see its item |

## Use Case Items

Every use case is an OpenFastTrace item (`uc~`): it covers its actors, and its scenarios cover it together with the requirement they prove; the process it runs comes with its backlog issue.

### non-deterministic-statement-acceptor

`uc~write-intake.non-deterministic-statement-acceptor~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~anonymous-caller~1`

Needs: scn

### row-naming-write-checker

`uc~write-intake.row-naming-write-checker~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~anonymous-caller~1`

Needs: scn

### provisioning-only-access-guard

`uc~write-intake.provisioning-only-access-guard~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~anonymous-caller~1`

Needs: scn

### replicable-schema-declarer

`uc~write-intake.replicable-schema-declarer~1`

Status: proposed

Covers:
- `act~client-application~1`

Needs: scn

### hidden-non-determinism-detector

`uc~write-intake.hidden-non-determinism-detector~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~anonymous-caller~1`

Needs: scn

### reference-executor

`uc~write-intake.reference-executor~1`

Status: proposed

Covers:
- `act~client-application~1`

Needs: scn

### asynchronous-write-acceptor

`uc~write-intake.asynchronous-write-acceptor~1`

Status: proposed

Covers:
- `act~client-application~1`

Needs: scn

### asynchronous-outcome-reporter

`uc~write-intake.asynchronous-outcome-reporter~1`

Status: proposed

Covers:
- `act~client-application~1`

Needs: scn

### producer-session-keeper

`uc~write-intake.producer-session-keeper~1`

Status: proposed

Covers:
- `act~client-application~1`

Needs: scn

### write-mode-dispatcher

`uc~write-intake.write-mode-dispatcher~1`

Status: proposed

Covers:
- `act~client-application~1`

Needs: scn

### intake-validator

`uc~write-intake.intake-validator~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~anonymous-caller~1`

Needs: scn

### partition-change-marker-appender

`uc~transaction-log.partition-change-marker-appender~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### partition-change-write-router

`uc~write-intake.partition-change-write-router~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~anonymous-caller~1`

Needs: scn

### partition-column-declarer

`uc~transaction-log.partition-column-declarer~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### producer-contract-keeper

`uc~write-intake.producer-contract-keeper~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~anonymous-caller~1`

Needs: scn

### transaction-partition-resolver

`uc~write-intake.transaction-partition-resolver~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~anonymous-caller~1`

Needs: scn

### conflicting-write-retrier

`uc~write-intake.conflicting-write-retrier~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~anonymous-caller~1`

Needs: scn

### ddl-applier

`uc~log-apply.ddl-applier~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### ddl-checker

`uc~write-intake.ddl-checker~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~anonymous-caller~1`

Needs: scn

### migration-hold-lifter

`uc~write-intake.migration-hold-lifter~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### migration-write-holder

`uc~write-intake.migration-write-holder~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### reference-migration-runner

`uc~log-apply.reference-migration-runner~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### partitioning-checker

`uc~write-intake.partitioning-checker~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~anonymous-caller~1`

Needs: scn

### statement-support-checker

`uc~write-intake.statement-support-checker~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~anonymous-caller~1`

Needs: scn

### reference-result-forwarder

`uc~write-intake.reference-result-forwarder~1`

Status: proposed

Covers:
- `act~client-application~1`

Needs: scn

### write-submitter

`uc~write-intake.write-submitter~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~anonymous-caller~1`

Needs: scn


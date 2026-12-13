# Operations Use Cases

The use cases of the operations bounded context ([model](model.md)), with their actors. Their Gherkin scenarios are filed under the requirements they prove, listed in the [feature](feature.md); how they connect to the other contexts is in the global [Use Cases](../use_cases.md).

| Bounded context (module) | Activity | Use case | Actor |
|---|---|---|---|
| [Operations](model.md) (`operations`) | `startup` | `configuration-database-migrator` | Service instance |
| [Operations](model.md) (`operations`) | `operations` | `gateway-actor-host` | Service instance, Administrator |
| [Operations](model.md) (`operations`) | `operations` | `actor-coordinator` | Client application, Service instance |
| [Operations](model.md) (`operations`) | `administration` | `configuration-event-recorder` | Administrator, Service instance |
| [Operations](model.md) (`operations`) | `administration` | `administrator-action-recorder` | Administrator |
| [Operations](model.md) (`operations`) | `monitoring` | `health-reporter` | Administrator, Service instance |
| [Operations](model.md) (`operations`) | `operations` | `instance-leader-elector` | Service instance, Administrator |
| [Operations](model.md) (`operations`) | `administration` | `error-answerer` | Administrator, Developer |

## Use Case Items

Every use case is an OpenFastTrace item (`uc~`, ADR-10): it covers the process that runs it and its actors, and its scenarios cover it together with the requirement they prove.

### configuration-database-migrator

`uc~operations.configuration-database-migrator~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~service-instance~1`

Needs: scn

### gateway-actor-host

`uc~operations.gateway-actor-host~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~service-instance~1`
- `act~administrator~1`

Needs: scn

### actor-coordinator

`uc~operations.actor-coordinator~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~service-instance~1`

Needs: scn

### configuration-event-recorder

`uc~operations.configuration-event-recorder~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~administrator~1`
- `act~service-instance~1`

Needs: scn

### administrator-action-recorder

`uc~operations.administrator-action-recorder~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~administrator~1`

Needs: scn

### health-reporter

`uc~operations.health-reporter~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~administrator~1`
- `act~service-instance~1`

Needs: scn

### error-answerer

`uc~operations.error-answerer~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~administrator~1`
- `act~developer~1`

Needs: scn

### instance-leader-elector

`uc~operations.instance-leader-elector~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~service-instance~1`
- `act~administrator~1`

Needs: scn

### job-rerunner

`uc~operations.job-rerunner~1`

Status: proposed

Covers:
- `act~administrator~1`
- `act~service-instance~1`

Needs: scn

### refusal-status-chooser

`uc~operations.refusal-status-chooser~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~administrator~1`

Needs: scn

### api-contract-keeper

`uc~operations.api-contract-keeper~1`

Status: proposed

Covers:
- `act~developer~1`
- `act~administrator~1`

Needs: scn

### operation-tracker

`uc~operations.operation-tracker~1`

Status: proposed

Covers:
- `act~administrator~1`

Needs: scn

### database-connection-securer

`uc~operations.database-connection-securer~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn


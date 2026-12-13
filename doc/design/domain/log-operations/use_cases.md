# Log Operations Use Cases

The use cases of the log operations bounded context ([model](model.md)), with their actors. Their scenarios are filed under the requirements they prove, listed in [feature.md](feature.md).

| Bounded context (module) | Activity | Use case | Actor |
|---|---|---|---|
| [Log Operations](model.md) (`log-operations`) | `log-operations` | `reference-promoter` | see its item |
| [Log Operations](model.md) (`log-operations`) | `log-operations` | `unavailable-dependency-operator` | see its item |
| [Log Operations](model.md) (`log-operations`) | `log-operations` | `urgency-mode-switcher` | see its item |
| [Log Operations](model.md) (`log-operations`) | `log-operations` | `divergent-row-repairer` | see its item |
| [Log Operations](model.md) (`log-operations`) | `log-operations` | `table-difference-finder` | see its item |
| [Log Operations](model.md) (`log-operations`) | `log-operations` | `operator-ui-status-viewer` | see its item |
| [Log Operations](model.md) (`log-operations`) | `log-operations` | `old-record-purger` | see its item |
| [Log Operations](model.md) (`log-operations`) | `log-operations` | `service-objective-meter` | see its item |
| [Log Operations](model.md) (`log-operations`) | `log-operations` | `failed-log-entry-skipper` | see its item |
| [Log Operations](model.md) (`log-operations`) | `log-operations` | `skipped-entry-applier` | see its item |
| [Log Operations](model.md) (`log-operations`) | `log-operations` | `decisive-moment-verifier` | see its item |
| [Log Operations](model.md) (`log-operations`) | `log-operations` | `apply-history-viewer` | see its item |
| [Log Operations](model.md) (`log-operations`) | `log-operations` | `log-status-viewer` | see its item |
| [Log Operations](model.md) (`log-operations`) | `log-operations` | `service-information-viewer` | see its item |

## Use Case Items

Every use case is an OpenFastTrace item (`uc~`): it covers its actors, and its scenarios cover it together with the requirement they prove; the process it runs comes with its backlog issue.

### reference-promoter

`uc~transaction-log.reference-promoter~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### unavailable-dependency-operator

`uc~log-operations.unavailable-dependency-operator~1`

Status: proposed

Covers:
- `act~operator~1`

Needs: scn

### urgency-mode-switcher

`uc~transaction-log.urgency-mode-switcher~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### divergent-row-repairer

`uc~log-operations.divergent-row-repairer~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### table-difference-finder

`uc~log-operations.table-difference-finder~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### operator-ui-status-viewer

`uc~log-operations.operator-ui-status-viewer~1`

Status: proposed

Covers:
- `act~operator~1`
- `act~anonymous-caller~1`

Needs: scn

### old-record-purger

`uc~log-operations.old-record-purger~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### service-objective-meter

`uc~log-operations.service-objective-meter~1`

Status: proposed

Covers:
- `act~operator~1`

Needs: scn

### failed-log-entry-skipper

`uc~log-operations.failed-log-entry-skipper~1`

Status: proposed

Covers:
- `act~administrator~1`

Needs: scn

### skipped-entry-applier

`uc~log-apply.skipped-entry-applier~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### decisive-moment-verifier

`uc~log-operations.decisive-moment-verifier~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### apply-history-viewer

`uc~log-operations.apply-history-viewer~1`

Status: proposed

Covers:
- `act~operator~1`

Needs: scn

### log-status-viewer

`uc~log-operations.log-status-viewer~1`

Status: proposed

Covers:
- `act~operator~1`
- `act~anonymous-caller~1`

Needs: scn

### service-information-viewer

`uc~log-operations.service-information-viewer~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~operator~1`
- `act~administrator~1`

Needs: scn


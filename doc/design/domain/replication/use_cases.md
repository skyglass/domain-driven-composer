# Replication Use Cases

The use cases of the replication bounded context ([model](model.md)), with their actors. Their Gherkin scenarios are filed under the requirements they prove, listed in the [feature](feature.md); how they connect to the other contexts is in the global [Use Cases](../use_cases.md).

| Bounded context (module) | Activity | Use case | Actor |
|---|---|---|---|
| [Replication](model.md) (`replication`) | `replication` | `subscriber-applier` | Service instance |
| [Replication](model.md) (`replication`) | `replication` | `transaction-checksum-verifier` | Service instance, Administrator |
| [Replication](model.md) (`replication`) | `replication` | `subscriber-promoter` | Service instance, Administrator |

## Use Case Items

Every use case is an OpenFastTrace item (`uc~`, ADR-10): it covers the process that runs it and its actors, and its scenarios cover it together with the requirement they prove.

### subscriber-applier

`uc~replication.subscriber-applier~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~service-instance~1`

Needs: scn

### transaction-checksum-verifier

`uc~replication.transaction-checksum-verifier~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~service-instance~1`
- `act~administrator~1`

Needs: scn

### subscriber-promoter

`uc~replication.subscriber-promoter~1`

Status: proposed

Covers:
- `bp~survive-an-outage-of-the-reference-database~1`
- `act~service-instance~1`
- `act~administrator~1`

Needs: scn

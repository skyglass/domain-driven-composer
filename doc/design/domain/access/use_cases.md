# Access Use Cases

The use cases of the access bounded context ([model](model.md)), with their actors. Their Gherkin scenarios are filed under the requirements they prove, listed in the [feature](feature.md); how they connect to the other contexts is in the global [Use Cases](../use_cases.md).

| Bounded context (module) | Activity | Use case | Actor |
|---|---|---|---|
| [Access](model.md) (`access`) | `authentication` | `token-login-admitter` | Client application, DBA |
| [Access](model.md) (`access`) | `readiness` | `grant-readiness-checker` | Service instance, DBA |

## Use Case Items

Every use case is an OpenFastTrace item (`uc~`, ADR-10): it covers the process that runs it and its actors, and its scenarios cover it together with the requirement they prove.

### token-login-admitter

`uc~access.token-login-admitter~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~dba~1`

Needs: scn

### grant-readiness-checker

`uc~access.grant-readiness-checker~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~service-instance~1`
- `act~dba~1`

Needs: scn

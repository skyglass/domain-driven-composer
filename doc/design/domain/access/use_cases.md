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

### client-authorizer

`uc~access.client-authorizer~1`

Status: proposed

Covers:
- `act~client-application~1`
- `act~administrator~1`
- `act~service-instance~1`

Needs: scn

### grant-snapshot-refresher

`uc~access.grant-snapshot-refresher~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### read-query-authorizer

`uc~access.read-query-authorizer~1`

Status: proposed

Covers:
- `act~client-application~1`

Needs: scn

### repeated-refusal-alerter

`uc~access.repeated-refusal-alerter~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### statement-policy-evaluator

`uc~access.statement-policy-evaluator~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### release-rollout-coordinator

`uc~access.release-rollout-coordinator~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### dpop-token-verifier

`uc~access.dpop-token-verifier~1`

Status: proposed

Covers:
- `act~service-instance~1`

Needs: scn

### schema-client-viewer

`uc~access.schema-client-viewer~1`

Status: proposed

Covers:
- `act~administrator~1`

Needs: scn

### statement-policy-changer

`uc~access.statement-policy-changer~1`

Status: proposed

Covers:
- `act~administrator~1`

Needs: scn

### administrator-action-viewer

`uc~access.administrator-action-viewer~1`

Status: proposed

Covers:
- `act~auditor~1`

Needs: scn

### client-view-duty-checker

`uc~access.client-view-duty-checker~1`

Status: proposed

Covers:
- `act~administrator~1`

Needs: scn

### key-refresh-duty-checker

`uc~access.key-refresh-duty-checker~1`

Status: proposed

Covers:
- `act~administrator~1`
- `act~service-instance~1`

Needs: scn

### policy-change-duty-checker

`uc~access.policy-change-duty-checker~1`

Status: proposed

Covers:
- `act~administrator~1`

Needs: scn

### signing-key-refresher

`uc~access.signing-key-refresher~1`

Status: proposed

Covers:
- `act~administrator~1`
- `act~service-instance~1`

Needs: scn

### role-access-checker

`uc~access.role-access-checker~1`

Status: proposed

Covers:
- `act~administrator~1`
- `act~client-application~1`

Needs: scn


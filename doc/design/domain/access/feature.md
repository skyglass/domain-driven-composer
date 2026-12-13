# Access

`feat~access~1`

Access admits logins with OpenID tokens through a pluggable identity provider (Keycloak for now) and checks at readiness that the DBA has provided every role and grant the gateway needs; the gateway acts for no one, creates no role, and grants nothing.

Status: proposed

Covers:
- `feat~domain-driven-composer~1`

Needs: req

## Requirements

| Requirement | Scenarios (use case) |
|-------------|----------------------|
| [`req~log-in-with-an-openid-token~1`](requirements/log-in-with-an-openid-token/requirement.md) Log In with an OpenID Token | [token-login-admitter](requirements/log-in-with-an-openid-token/token-login-admitter/scenarios.feature) |
| [`req~check-the-provided-grants-at-readiness~1`](requirements/check-the-provided-grants-at-readiness/requirement.md) Check the Provided Grants at Readiness | [grant-readiness-checker](requirements/check-the-provided-grants-at-readiness/grant-readiness-checker/scenarios.feature) |

Model: [model](model.md), [glossary](glossary.md), [entity model](entity_model_relationship.md), [use cases](use_cases.md), [processes](processes/README.md).
| [`req~client-authorization~1`](requirements/client-authorization/requirement.md) | [client-authorizer](requirements/client-authorization/client-authorizer/scenarios.feature), [grant-snapshot-refresher](requirements/client-authorization/grant-snapshot-refresher/scenarios.feature), [read-query-authorizer](requirements/client-authorization/read-query-authorizer/scenarios.feature), [repeated-refusal-alerter](requirements/client-authorization/repeated-refusal-alerter/scenarios.feature), [statement-policy-evaluator](requirements/client-authorization/statement-policy-evaluator/scenarios.feature) |
| [`req~coordinated-release-rollout~1`](requirements/coordinated-release-rollout/requirement.md) | [release-rollout-coordinator](requirements/coordinated-release-rollout/release-rollout-coordinator/scenarios.feature) |
| [`req~dpop-bound-client-tokens~1`](requirements/dpop-bound-client-tokens/requirement.md) | [dpop-token-verifier](requirements/dpop-bound-client-tokens/dpop-token-verifier/scenarios.feature) |
| [`req~role-based-access-control~2`](requirements/role-based-access-control/requirement.md) | [role-access-checker](requirements/role-based-access-control/role-access-checker/scenarios.feature) |
| [`req~schema-client-registry~1`](requirements/schema-client-registry/requirement.md) | [schema-client-viewer](requirements/schema-client-registry/schema-client-viewer/scenarios.feature), [statement-policy-changer](requirements/schema-client-registry/statement-policy-changer/scenarios.feature) |
| [`req~separated-administrator-duties~1`](requirements/separated-administrator-duties/requirement.md) | [administrator-action-viewer](requirements/separated-administrator-duties/administrator-action-viewer/scenarios.feature), [client-view-duty-checker](requirements/separated-administrator-duties/client-view-duty-checker/scenarios.feature), [key-refresh-duty-checker](requirements/separated-administrator-duties/key-refresh-duty-checker/scenarios.feature), [policy-change-duty-checker](requirements/separated-administrator-duties/policy-change-duty-checker/scenarios.feature) |
| [`req~signing-key-refresh~1`](requirements/signing-key-refresh/requirement.md) | [signing-key-refresher](requirements/signing-key-refresh/signing-key-refresher/scenarios.feature) |

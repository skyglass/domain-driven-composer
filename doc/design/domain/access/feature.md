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

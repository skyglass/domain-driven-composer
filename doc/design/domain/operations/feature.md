# Operations

`feat~operations~1`

Operations keeps the gateway's own configuration in a configuration database migrated by Flyway, serves the admin REST API, reports health and readiness, records every administrator action, and answers every error with a code and a mitigation.

Status: proposed

Covers:
- `feat~domain-driven-composer~1`

Needs: req

## Requirements

| Requirement | Scenarios (use case) |
|-------------|----------------------|
| [`req~keep-the-configuration-in-a-configuration-database~1`](requirements/keep-the-configuration-in-a-configuration-database/requirement.md) Keep the Configuration in a Configuration Database | [configuration-database-migrator](requirements/keep-the-configuration-in-a-configuration-database/configuration-database-migrator/scenarios.feature) |
| [`req~host-the-gateways-own-lifecycles-as-actors~1`](requirements/host-the-gateways-own-lifecycles-as-actors/requirement.md) Host the Gateway's Own Lifecycles as Actors | [gateway-actor-host](requirements/host-the-gateways-own-lifecycles-as-actors/gateway-actor-host/scenarios.feature) |
| [`req~coordinate-client-actors-through-the-gateway~1`](requirements/coordinate-client-actors-through-the-gateway/requirement.md) Coordinate Client Actors Through the Gateway | [actor-coordinator](requirements/coordinate-client-actors-through-the-gateway/actor-coordinator/scenarios.feature) |
| [`req~keep-the-gateways-own-state-as-events~1`](requirements/keep-the-gateways-own-state-as-events/requirement.md) Keep the Gateway's Own State as Events | [configuration-event-recorder](requirements/keep-the-gateways-own-state-as-events/configuration-event-recorder/scenarios.feature) |
| [`req~audit-administrator-actions~1`](requirements/audit-administrator-actions/requirement.md) Audit Administrator Actions | [administrator-action-recorder](requirements/audit-administrator-actions/administrator-action-recorder/scenarios.feature) |
| [`req~report-health-and-readiness~1`](requirements/report-health-and-readiness/requirement.md) Report Health and Readiness | [health-reporter](requirements/report-health-and-readiness/health-reporter/scenarios.feature) |
| [`req~elect-one-leader-among-the-gateways-instances~1`](requirements/elect-one-leader-among-the-gateways-instances/requirement.md) Elect One Leader Among the Gateway's Instances | [instance-leader-elector](requirements/elect-one-leader-among-the-gateways-instances/instance-leader-elector/scenarios.feature) |

Model: [model](model.md), [glossary](glossary.md), [entity model](entity_model_relationship.md), [use cases](use_cases.md), [processes](processes/README.md).

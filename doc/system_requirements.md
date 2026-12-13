# System Requirements

## Introduction

Domain-Driven Composer lets developers build applications on a domain-driven, event-sourced model without writing SQL
and without an object-relational mapper, on the relational database they already have.

* A developer marks the aggregates of the domain model with Java annotations: the aggregate, its identity, its fields
  and their types, its commands, its domain events with their versions, and the channels each event goes to. The
  business rules are Gherkin scenarios and OpenFastTrace domain items.
* At build time, the composer turns these annotations into a JSON domain schema. It also generates, in the dialect of
  the chosen database plugin, a domain repository per aggregate and the DDL of its tables.
* Every save is one event-sourcing transaction of plain SQL:
  * the events are appended to an append-only, time-partitioned event table, which is the only source of truth;
  * the current state, derived from the events, is written to a state table with the validity period of every state;
  * one outbox row is written for each channel of each event.
* Anyone can read events, state, and state as of any past time with the database's own SQL. Any state can be
  rebuilt by replaying its events, and a wrong event is corrected by rewinding and replaying, never by changing
  history.
* Clients reach the database through a scalable SQL gateway that serves the database's own wire protocol and forwards
  each client's own login. Ordinary SQL passes through unchanged. Later milestones replicate replicable schemas to
  subscriber databases and promote a subscriber when the reference database is down.
* The gateway keeps its own state the same way: its configuration is event-sourced with the repositories the composer
  generates.

PostgreSQL is the only supported database for now. Every database-specific part is a plugin behind database-neutral
ports (`constr~database-neutral-core~1`).

## Notation

This document defines the product feature with OpenFastTrace and is the index of every requirement. The requirements
are grouped by feature, and a feature is one bounded context of the [domain model](design/domain/README.md) (ADR-9):

```text
doc/system_requirements.md                         feat~domain-driven-composer~1 and this index
doc/design/domain/<context>/feature.md             feat~<context>~1, covers the product feature
doc/design/domain/<context>/requirements/<requirement>/requirement.md
                                                   req~<requirement>~N, covers feat~<context>~1
doc/design/domain/<context>/requirements/<requirement>/<use-case>/scenarios.feature
                                                   scn~<context>.<use-case>-<behavior>~N
doc/design/domain/requirements/global/<requirement>/requirement.md
                                                   req~<requirement>~N, product-wide, covers feat~domain-driven-composer~1
doc/design/domain/requirements/security/<requirement>/requirement.md
                                                   req~<requirement>~N, a security requirement no context owns
```

Gherkin scenarios are OpenFastTrace `scn` items (ADR-8). Items with `Status: proposed` are specified but not yet
implemented, and scenarios tagged `@pending` do not run yet; see
[Staging Proposed Trace Items](developer_guide.md#staging-proposed-trace-items).

## Features

### Domain-Driven Composer

`feat~domain-driven-composer~1`

Developers describe aggregates, commands, events, and channels with annotations and business rules with scenarios.
They get generated repositories that persist every save as an event-sourcing transaction of plain SQL. Clients use
any SQL through a database-neutral, scalable gateway with their own logins, and the gateway hosts its own state the
same way.

Status: proposed

Needs: feat, req

## Requirements

`SpecificationLayoutTest` keeps this index, the `feature.md` of every context, and the folders the same (ADR-9).

| Feature | Requirement | Use cases |
|---------|-------------|-----------|
| [`feat~domain-driven-composer~1`](#domain-driven-composer) | [`req~answer-errors-with-codes-and-mitigations~1`](design/domain/requirements/global/answer-errors-with-codes-and-mitigations/requirement.md) Answer Errors with Codes and Mitigations | `error-answerer` |
| [`feat~composition~1`](design/domain/composition/feature.md) | [`req~describe-aggregates-with-annotations~1`](design/domain/composition/requirements/describe-aggregates-with-annotations/requirement.md) Describe Aggregates with Annotations | `domain-schema-compiler` |
|  | [`req~generate-the-aggregate-model-from-the-specification~1`](design/domain/composition/requirements/generate-the-aggregate-model-from-the-specification/requirement.md) Generate the Aggregate Model from the Specification | `aggregate-model-generator` |
|  | [`req~generate-the-tables-of-an-aggregate~1`](design/domain/composition/requirements/generate-the-tables-of-an-aggregate/requirement.md) Generate the Tables of an Aggregate | `aggregate-table-generator` |
|  | [`req~keep-events-as-the-only-source-of-truth~1`](design/domain/composition/requirements/keep-events-as-the-only-source-of-truth/requirement.md) Keep Events as the Only Source of Truth | `event-history-guard`, `state-rebuilder` |
|  | [`req~save-an-aggregate-with-a-generated-repository~1`](design/domain/composition/requirements/save-an-aggregate-with-a-generated-repository/requirement.md) Save an Aggregate with a Generated Repository | `aggregate-saver` |
|  | [`req~load-an-aggregate-from-its-events~1`](design/domain/composition/requirements/load-an-aggregate-from-its-events/requirement.md) Load an Aggregate from Its Events | `aggregate-loader` |
|  | [`req~record-the-source-of-every-event~1`](design/domain/composition/requirements/record-the-source-of-every-event/requirement.md) Record the Source of Every Event | `event-source-recorder` |
|  | [`req~link-aggregates-in-link-tables~1`](design/domain/composition/requirements/link-aggregates-in-link-tables/requirement.md) Link Aggregates in Link Tables | `aggregate-linker` |
|  | [`req~track-the-effectivity-of-links~1`](design/domain/composition/requirements/track-the-effectivity-of-links/requirement.md) Track the Effectivity of Links | `link-effectivity-tracker` |
|  | [`req~answer-as-of-queries-across-aggregates-from-point-in-time-tables~1`](design/domain/composition/requirements/answer-as-of-queries-across-aggregates-from-point-in-time-tables/requirement.md) Answer As-Of Queries Across Aggregates from Point-in-Time Tables | `point-in-time-table-builder` |
|  | [`req~query-with-raw-sql-in-a-domain-repository~1`](design/domain/composition/requirements/query-with-raw-sql-in-a-domain-repository/requirement.md) Query with Raw SQL in a Domain Repository | `repository-query-runner` |
|  | [`req~replay-events-into-event-handlers~1`](design/domain/composition/requirements/replay-events-into-event-handlers/requirement.md) Replay Events into Event Handlers | `event-processor-replayer` |
|  | [`req~query-aggregate-state-with-sql~1`](design/domain/composition/requirements/query-aggregate-state-with-sql/requirement.md) Query Aggregate State with SQL | `aggregate-state-reader` |
|  | [`req~deliver-events-to-their-channels~1`](design/domain/composition/requirements/deliver-events-to-their-channels/requirement.md) Deliver Events to Their Channels | `channel-event-publisher` |
|  | [`req~evolve-the-domain-model-without-breaking-older-clients~1`](design/domain/composition/requirements/evolve-the-domain-model-without-breaking-older-clients/requirement.md) Evolve the Domain Model Without Breaking Older Clients | `domain-schema-evolution-checker`, `event-upcaster` |
|  | [`req~coordinate-aggregates-with-process-managers~1`](design/domain/composition/requirements/coordinate-aggregates-with-process-managers/requirement.md) Coordinate Aggregates with Process Managers | `process-manager-runner` |
|  | [`req~skip-side-effects-on-replay~1`](design/domain/composition/requirements/skip-side-effects-on-replay/requirement.md) Skip Side Effects on Replay | `replay-guard` |
|  | [`req~write-in-parallel-without-table-locks~1`](design/domain/composition/requirements/write-in-parallel-without-table-locks/requirement.md) Write in Parallel Without Table Locks | `parallel-writer` |
|  | [`req~group-event-handlers-into-consumer-groups~1`](design/domain/composition/requirements/group-event-handlers-into-consumer-groups/requirement.md) Group Event Handlers into Consumer Groups | `consumer-group-coordinator` |
|  | [`req~read-current-state-and-history-efficiently~1`](design/domain/composition/requirements/read-current-state-and-history-efficiently/requirement.md) Read Current State and History Efficiently | `read-model-generator` |
|  | [`req~rewind-and-replay-from-snapshots~1`](design/domain/composition/requirements/rewind-and-replay-from-snapshots/requirement.md) Rewind and Replay from Snapshots | `snapshotter` |
|  | [`req~host-aggregates-as-event-sourced-actors~1`](design/domain/composition/requirements/host-aggregates-as-event-sourced-actors/requirement.md) Host Aggregates as Event-Sourced Actors | `actor-host` |
|  | [`req~schedule-durable-deadlines~1`](design/domain/composition/requirements/schedule-durable-deadlines/requirement.md) Schedule Durable Deadlines | `deadline-scheduler` |
|  | [`req~retry-failed-events-and-route-them-to-dead-letter-channels~1`](design/domain/composition/requirements/retry-failed-events-and-route-them-to-dead-letter-channels/requirement.md) Retry Failed Events and Route Them to Dead-Letter Channels | `dead-letter-router` |
|  | [`req~apply-every-event-once-per-handler~1`](design/domain/composition/requirements/apply-every-event-once-per-handler/requirement.md) Apply Every Event Once per Handler | `idempotency-guard` |
|  | [`req~account-for-every-event-of-every-consumer-group~1`](design/domain/composition/requirements/account-for-every-event-of-every-consumer-group/requirement.md) Account for Every Event of Every Consumer Group | `event-accountant` |
|  | [`req~describe-actors-with-the-products-own-annotations~1`](design/domain/composition/requirements/describe-actors-with-the-products-own-annotations/requirement.md) Describe Actors with the Product's Own Annotations | `actor-compiler` |
|  | [`req~park-events-that-a-replay-cannot-apply~1`](design/domain/composition/requirements/park-events-that-a-replay-cannot-apply/requirement.md) Park Events That a Replay Cannot Apply | `dead-letter-keeper` |
|  | [`req~correct-an-event-by-rewinding-and-replaying~1`](design/domain/composition/requirements/correct-an-event-by-rewinding-and-replaying/requirement.md) Correct an Event by Rewinding and Replaying | `event-corrector` |
| [`feat~statement-intake~1`](design/domain/statement-intake/feature.md) | [`req~pass-statements-through-unchanged~1`](design/domain/statement-intake/requirements/pass-statements-through-unchanged/requirement.md) Pass Statements Through Unchanged | `statement-forwarder` |
|  | [`req~translate-event-sourcing-messages-into-sql~1`](design/domain/statement-intake/requirements/translate-event-sourcing-messages-into-sql/requirement.md) Translate Event-Sourcing Messages into SQL | `message-translator`, `domain-schema-publisher` |
|  | [`req~connect-with-the-jdbc-driver~1`](design/domain/statement-intake/requirements/connect-with-the-jdbc-driver/requirement.md) Connect with the JDBC Driver | `jdbc-driver` |
|  | [`req~serve-many-sessions-with-few-database-connections~1`](design/domain/statement-intake/requirements/serve-many-sessions-with-few-database-connections/requirement.md) Serve Many Sessions with Few Database Connections | `connection-pooler` |
|  | [`req~route-reads-to-subscribers-and-writes-to-the-reference~1`](design/domain/statement-intake/requirements/route-reads-to-subscribers-and-writes-to-the-reference/requirement.md) Route Reads to Subscribers and Writes to the Reference | `statement-router` |
|  | [`req~open-sessions-with-the-clients-own-login~1`](design/domain/statement-intake/requirements/open-sessions-with-the-clients-own-login/requirement.md) Open Sessions with the Client's Own Login | `client-session-opener` |
|  | [`req~route-each-statement-by-its-schemas-configuration~1`](design/domain/statement-intake/requirements/route-each-statement-by-its-schemas-configuration/requirement.md) Route Each Statement by Its Schema's Configuration | `statement-route-resolver` |
|  | [`req~bound-and-drain-protocol-sessions~1`](design/domain/statement-intake/requirements/bound-and-drain-protocol-sessions/requirement.md) Bound and Drain Protocol Sessions | `protocol-session-keeper` |
|  | [`req~plug-in-database-providers~1`](design/domain/statement-intake/requirements/plug-in-database-providers/requirement.md) Plug In Database Providers | `database-provider-finder` |
| [`feat~access~1`](design/domain/access/feature.md) | [`req~log-in-with-an-openid-token~1`](design/domain/access/requirements/log-in-with-an-openid-token/requirement.md) Log In with an OpenID Token | `token-login-admitter` |
|  | [`req~check-the-provided-grants-at-readiness~1`](design/domain/access/requirements/check-the-provided-grants-at-readiness/requirement.md) Check the Provided Grants at Readiness | `grant-readiness-checker` |
| [`feat~operations~1`](design/domain/operations/feature.md) | [`req~keep-the-configuration-in-a-configuration-database~1`](design/domain/operations/requirements/keep-the-configuration-in-a-configuration-database/requirement.md) Keep the Configuration in a Configuration Database | `configuration-database-migrator` |
|  | [`req~host-the-gateways-own-lifecycles-as-actors~1`](design/domain/operations/requirements/host-the-gateways-own-lifecycles-as-actors/requirement.md) Host the Gateway's Own Lifecycles as Actors | `gateway-actor-host` |
|  | [`req~coordinate-client-actors-through-the-gateway~1`](design/domain/operations/requirements/coordinate-client-actors-through-the-gateway/requirement.md) Coordinate Client Actors Through the Gateway | `actor-coordinator` |
|  | [`req~keep-the-gateways-own-state-as-events~1`](design/domain/operations/requirements/keep-the-gateways-own-state-as-events/requirement.md) Keep the Gateway's Own State as Events | `configuration-event-recorder` |
|  | [`req~audit-administrator-actions~1`](design/domain/operations/requirements/audit-administrator-actions/requirement.md) Audit Administrator Actions | `administrator-action-recorder` |
|  | [`req~report-health-and-readiness~1`](design/domain/operations/requirements/report-health-and-readiness/requirement.md) Report Health and Readiness | `health-reporter` |

| [`feat~replication~1`](design/domain/replication/feature.md) | [`req~replicate-replicable-schemas-to-subscribers~1`](design/domain/replication/requirements/replicate-replicable-schemas-to-subscribers/requirement.md) Replicate Replicable Schemas to Subscribers | `subscriber-applier` |
|  | [`req~verify-every-replicated-transaction-by-its-checksum~1`](design/domain/replication/requirements/verify-every-replicated-transaction-by-its-checksum/requirement.md) Verify Every Replicated Transaction by Its Checksum | `transaction-checksum-verifier` |
|  | [`req~promote-a-subscriber-when-the-reference-is-down~1`](design/domain/replication/requirements/promote-a-subscriber-when-the-reference-is-down/requirement.md) Promote a Subscriber When the Reference Is Down | `subscriber-promoter` |

## Security Requirements

The requirements that protect clients' data and logins, each in its bounded context with its scenarios; their threats
and mitigations are in [Security Considerations](design/security_considerations.md).

* [`req~open-sessions-with-the-clients-own-login~1`](design/domain/statement-intake/requirements/open-sessions-with-the-clients-own-login/requirement.md)
* [`req~log-in-with-an-openid-token~1`](design/domain/access/requirements/log-in-with-an-openid-token/requirement.md)
* [`req~check-the-provided-grants-at-readiness~1`](design/domain/access/requirements/check-the-provided-grants-at-readiness/requirement.md)
* [`req~audit-administrator-actions~1`](design/domain/operations/requirements/audit-administrator-actions/requirement.md)
* [`req~verify-every-replicated-transaction-by-its-checksum~1`](design/domain/replication/requirements/verify-every-replicated-transaction-by-its-checksum/requirement.md)
* [`req~secure-database-connections~1`](design/domain/requirements/security/secure-database-connections/requirement.md)

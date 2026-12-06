# Composition

`feat~composition~1`

Composition turns the annotated domain model of an application into persistence: at build time, the composer reads the aggregates, their identity, fields and types, commands, events, and the channels of each event, writes the JSON domain schema, generates a domain repository per aggregate that saves and loads it as events and state with plain SQL, and generates the DDL of its tables, all in the dialect of the chosen database plugin. The developer writes no SQL; every client can still read everything with SQL.

Status: proposed

Covers:
- `feat~domain-driven-composer~1`

Needs: req

## Requirements

| Requirement | Scenarios (use case) |
|-------------|----------------------|
| [`req~describe-aggregates-with-annotations~1`](requirements/describe-aggregates-with-annotations/requirement.md) Describe Aggregates with Annotations | [domain-schema-compiler](requirements/describe-aggregates-with-annotations/domain-schema-compiler/scenarios.feature) |
| [`req~generate-the-aggregate-model-from-the-specification~1`](requirements/generate-the-aggregate-model-from-the-specification/requirement.md) Generate the Aggregate Model from the Specification | [aggregate-model-generator](requirements/generate-the-aggregate-model-from-the-specification/aggregate-model-generator/scenarios.feature) |
| [`req~generate-the-tables-of-an-aggregate~1`](requirements/generate-the-tables-of-an-aggregate/requirement.md) Generate the Tables of an Aggregate | [aggregate-table-generator](requirements/generate-the-tables-of-an-aggregate/aggregate-table-generator/scenarios.feature) |
| [`req~keep-events-as-the-only-source-of-truth~1`](requirements/keep-events-as-the-only-source-of-truth/requirement.md) Keep Events as the Only Source of Truth | [event-history-guard](requirements/keep-events-as-the-only-source-of-truth/event-history-guard/scenarios.feature), [state-rebuilder](requirements/keep-events-as-the-only-source-of-truth/state-rebuilder/scenarios.feature) |
| [`req~save-an-aggregate-with-a-generated-repository~1`](requirements/save-an-aggregate-with-a-generated-repository/requirement.md) Save an Aggregate with a Generated Repository | [aggregate-saver](requirements/save-an-aggregate-with-a-generated-repository/aggregate-saver/scenarios.feature) |
| [`req~load-an-aggregate-from-its-events~1`](requirements/load-an-aggregate-from-its-events/requirement.md) Load an Aggregate from Its Events | [aggregate-loader](requirements/load-an-aggregate-from-its-events/aggregate-loader/scenarios.feature) |
| [`req~record-the-source-of-every-event~1`](requirements/record-the-source-of-every-event/requirement.md) Record the Source of Every Event | [event-source-recorder](requirements/record-the-source-of-every-event/event-source-recorder/scenarios.feature) |
| [`req~link-aggregates-in-link-tables~1`](requirements/link-aggregates-in-link-tables/requirement.md) Link Aggregates in Link Tables | [aggregate-linker](requirements/link-aggregates-in-link-tables/aggregate-linker/scenarios.feature) |
| [`req~track-the-effectivity-of-links~1`](requirements/track-the-effectivity-of-links/requirement.md) Track the Effectivity of Links | [link-effectivity-tracker](requirements/track-the-effectivity-of-links/link-effectivity-tracker/scenarios.feature) |
| [`req~answer-as-of-queries-across-aggregates-from-point-in-time-tables~1`](requirements/answer-as-of-queries-across-aggregates-from-point-in-time-tables/requirement.md) Answer As-Of Queries Across Aggregates from Point-in-Time Tables | [point-in-time-table-builder](requirements/answer-as-of-queries-across-aggregates-from-point-in-time-tables/point-in-time-table-builder/scenarios.feature) |
| [`req~query-with-raw-sql-in-a-domain-repository~1`](requirements/query-with-raw-sql-in-a-domain-repository/requirement.md) Query with Raw SQL in a Domain Repository | [repository-query-runner](requirements/query-with-raw-sql-in-a-domain-repository/repository-query-runner/scenarios.feature) |
| [`req~replay-events-into-event-handlers~1`](requirements/replay-events-into-event-handlers/requirement.md) Replay Events into Event Handlers | [event-processor-replayer](requirements/replay-events-into-event-handlers/event-processor-replayer/scenarios.feature) |
| [`req~query-aggregate-state-with-sql~1`](requirements/query-aggregate-state-with-sql/requirement.md) Query Aggregate State with SQL | [aggregate-state-reader](requirements/query-aggregate-state-with-sql/aggregate-state-reader/scenarios.feature) |
| [`req~deliver-events-to-their-channels~1`](requirements/deliver-events-to-their-channels/requirement.md) Deliver Events to Their Channels | [channel-event-publisher](requirements/deliver-events-to-their-channels/channel-event-publisher/scenarios.feature) |
| [`req~evolve-the-domain-model-without-breaking-older-clients~1`](requirements/evolve-the-domain-model-without-breaking-older-clients/requirement.md) Evolve the Domain Model Without Breaking Older Clients | [domain-schema-evolution-checker](requirements/evolve-the-domain-model-without-breaking-older-clients/domain-schema-evolution-checker/scenarios.feature), [event-upcaster](requirements/evolve-the-domain-model-without-breaking-older-clients/event-upcaster/scenarios.feature) |
| [`req~coordinate-aggregates-with-process-managers~1`](requirements/coordinate-aggregates-with-process-managers/requirement.md) Coordinate Aggregates with Process Managers | [process-manager-runner](requirements/coordinate-aggregates-with-process-managers/process-manager-runner/scenarios.feature) |
| [`req~skip-side-effects-on-replay~1`](requirements/skip-side-effects-on-replay/requirement.md) Skip Side Effects on Replay | [replay-guard](requirements/skip-side-effects-on-replay/replay-guard/scenarios.feature) |
| [`req~write-in-parallel-without-table-locks~1`](requirements/write-in-parallel-without-table-locks/requirement.md) Write in Parallel Without Table Locks | [parallel-writer](requirements/write-in-parallel-without-table-locks/parallel-writer/scenarios.feature) |
| [`req~group-event-handlers-into-consumer-groups~1`](requirements/group-event-handlers-into-consumer-groups/requirement.md) Group Event Handlers into Consumer Groups | [consumer-group-coordinator](requirements/group-event-handlers-into-consumer-groups/consumer-group-coordinator/scenarios.feature) |
| [`req~read-current-state-and-history-efficiently~1`](requirements/read-current-state-and-history-efficiently/requirement.md) Read Current State and History Efficiently | [read-model-generator](requirements/read-current-state-and-history-efficiently/read-model-generator/scenarios.feature) |
| [`req~rewind-and-replay-from-snapshots~1`](requirements/rewind-and-replay-from-snapshots/requirement.md) Rewind and Replay from Snapshots | [snapshotter](requirements/rewind-and-replay-from-snapshots/snapshotter/scenarios.feature) |
| [`req~host-aggregates-as-event-sourced-actors~1`](requirements/host-aggregates-as-event-sourced-actors/requirement.md) Host Aggregates as Event-Sourced Actors | [actor-host](requirements/host-aggregates-as-event-sourced-actors/actor-host/scenarios.feature) |
| [`req~schedule-durable-deadlines~1`](requirements/schedule-durable-deadlines/requirement.md) Schedule Durable Deadlines | [deadline-scheduler](requirements/schedule-durable-deadlines/deadline-scheduler/scenarios.feature) |
| [`req~retry-failed-events-and-route-them-to-dead-letter-channels~1`](requirements/retry-failed-events-and-route-them-to-dead-letter-channels/requirement.md) Retry Failed Events and Route Them to Dead-Letter Channels | [dead-letter-router](requirements/retry-failed-events-and-route-them-to-dead-letter-channels/dead-letter-router/scenarios.feature) |
| [`req~apply-every-event-once-per-handler~1`](requirements/apply-every-event-once-per-handler/requirement.md) Apply Every Event Once per Handler | [idempotency-guard](requirements/apply-every-event-once-per-handler/idempotency-guard/scenarios.feature) |
| [`req~account-for-every-event-of-every-consumer-group~1`](requirements/account-for-every-event-of-every-consumer-group/requirement.md) Account for Every Event of Every Consumer Group | [event-accountant](requirements/account-for-every-event-of-every-consumer-group/event-accountant/scenarios.feature) |
| [`req~describe-actors-with-the-products-own-annotations~1`](requirements/describe-actors-with-the-products-own-annotations/requirement.md) Describe Actors with the Product's Own Annotations | [actor-compiler](requirements/describe-actors-with-the-products-own-annotations/actor-compiler/scenarios.feature) |
| [`req~park-events-that-a-replay-cannot-apply~1`](requirements/park-events-that-a-replay-cannot-apply/requirement.md) Park Events That a Replay Cannot Apply | [dead-letter-keeper](requirements/park-events-that-a-replay-cannot-apply/dead-letter-keeper/scenarios.feature) |
| [`req~correct-an-event-by-rewinding-and-replaying~1`](requirements/correct-an-event-by-rewinding-and-replaying/requirement.md) Correct an Event by Rewinding and Replaying | [event-corrector](requirements/correct-an-event-by-rewinding-and-replaying/event-corrector/scenarios.feature) |

Model: [model](model.md), [glossary](glossary.md), [entity model](entity_model_relationship.md), [use cases](use_cases.md), [processes](processes/README.md).

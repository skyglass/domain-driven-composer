# Replication

`feat~replication~1`

Replication keeps replicable schemas of the reference database the same on subscriber databases, in commit order, through the replication port of the database plugin, verifies every applied transaction by a checksum chained over the journal, detects direct writes to a subscriber, and promotes the most advanced subscriber when the reference has been down for longer than configured.

Status: proposed

Covers:
- `feat~domain-driven-composer~1`

Needs: req

## Requirements

| Requirement | Scenarios (use case) |
|-------------|----------------------|
| [`req~replicate-replicable-schemas-to-subscribers~1`](requirements/replicate-replicable-schemas-to-subscribers/requirement.md) Replicate Replicable Schemas to Subscribers | [subscriber-applier](requirements/replicate-replicable-schemas-to-subscribers/subscriber-applier/scenarios.feature) |
| [`req~verify-every-replicated-transaction-by-its-checksum~1`](requirements/verify-every-replicated-transaction-by-its-checksum/requirement.md) Verify Every Replicated Transaction by Its Checksum | [transaction-checksum-verifier](requirements/verify-every-replicated-transaction-by-its-checksum/transaction-checksum-verifier/scenarios.feature) |
| [`req~promote-a-subscriber-when-the-reference-is-down~1`](requirements/promote-a-subscriber-when-the-reference-is-down/requirement.md) Promote a Subscriber When the Reference Is Down | [subscriber-promoter](requirements/promote-a-subscriber-when-the-reference-is-down/subscriber-promoter/scenarios.feature) |

Model: [model](model.md), [glossary](glossary.md), [entity model](entity_model_relationship.md), [use cases](use_cases.md), [processes](processes/README.md).

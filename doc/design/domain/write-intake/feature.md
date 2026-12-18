# Write Intake

`feat~write-intake~1`

Accepts SQL write statements from producers, decides whether they are logged with fixed values and where they belong (partition bucket or global log), and appends each accepted submission to the transaction log as one log transaction. Nothing is executed in PostgreSQL while a request is answered.

Status: proposed

Covers:
- `feat~sql-gateway-composer~1`

Needs: req

## Requirements

| Requirement | Scenarios (use case) |
|-------------|----------------------|
| [`req~accept-non-deterministic-statements~2`](requirements/accept-non-deterministic-statements/requirement.md) | [non-deterministic-statement-acceptor](requirements/accept-non-deterministic-statements/non-deterministic-statement-acceptor/scenarios.feature) |
| [`req~accept-only-writes-that-name-their-rows~1`](requirements/accept-only-writes-that-name-their-rows/requirement.md) | [row-naming-write-checker](requirements/accept-only-writes-that-name-their-rows/row-naming-write-checker/scenarios.feature) |
| [`req~access-changes-only-through-provisioning~1`](requirements/access-changes-only-through-provisioning/requirement.md) | [provisioning-only-access-guard](requirements/access-changes-only-through-provisioning/provisioning-only-access-guard/scenarios.feature) |
| [`req~create-replicable-virtual-schemas-with-sql~1`](requirements/create-replicable-virtual-schemas-with-sql/requirement.md) | [replicable-schema-declarer](requirements/create-replicable-virtual-schemas-with-sql/replicable-schema-declarer/scenarios.feature) |
| [`req~detect-hidden-non-determinism~1`](requirements/detect-hidden-non-determinism/requirement.md) | [hidden-non-determinism-detector](requirements/detect-hidden-non-determinism/hidden-non-determinism-detector/scenarios.feature) |
| [`req~explicit-reference-execution~1`](requirements/explicit-reference-execution/requirement.md) | [reference-executor](requirements/explicit-reference-execution/reference-executor/scenarios.feature) |
| [`req~intake-validation~1`](requirements/intake-validation/requirement.md) | [intake-validator](requirements/intake-validation/intake-validator/scenarios.feature) |
| [`req~write-asynchronously-into-a-buffered-schema~1`](requirements/write-asynchronously-into-a-buffered-schema/requirement.md) | [asynchronous-write-acceptor](requirements/write-asynchronously-into-a-buffered-schema/asynchronous-write-acceptor/scenarios.feature) |
| [`req~order-asynchronous-writes-of-a-producer~1`](requirements/order-asynchronous-writes-of-a-producer/requirement.md) | [producer-session-keeper](requirements/order-asynchronous-writes-of-a-producer/producer-session-keeper/scenarios.feature) |
| [`req~choose-synchronous-or-asynchronous-writes-in-every-client~1`](requirements/choose-synchronous-or-asynchronous-writes-in-every-client/requirement.md) | [write-mode-dispatcher](requirements/choose-synchronous-or-asynchronous-writes-in-every-client/write-mode-dispatcher/scenarios.feature) |
| [`req~partition-column-changes~1`](requirements/partition-column-changes/requirement.md) | [partition-change-marker-appender](requirements/partition-column-changes/partition-change-marker-appender/scenarios.feature), [partition-change-write-router](requirements/partition-column-changes/partition-change-write-router/scenarios.feature), [partition-column-declarer](requirements/partition-column-changes/partition-column-declarer/scenarios.feature) |
| [`req~producer-contract~3`](requirements/producer-contract/requirement.md) | [producer-contract-keeper](requirements/producer-contract/producer-contract-keeper/scenarios.feature) |
| [`req~resolve-transaction-partition~1`](requirements/resolve-transaction-partition/requirement.md) | [transaction-partition-resolver](requirements/resolve-transaction-partition/transaction-partition-resolver/scenarios.feature) |
| [`req~retry-conflicting-writes-from-fresh-data~1`](requirements/retry-conflicting-writes-from-fresh-data/requirement.md) | [conflicting-write-retrier](requirements/retry-conflicting-writes-from-fresh-data/conflicting-write-retrier/scenarios.feature) |
| [`req~safe-ddl~5`](requirements/safe-ddl/requirement.md) | [ddl-applier](requirements/safe-ddl/ddl-applier/scenarios.feature), [ddl-checker](requirements/safe-ddl/ddl-checker/scenarios.feature), [migration-hold-lifter](requirements/safe-ddl/migration-hold-lifter/scenarios.feature), [migration-write-holder](requirements/safe-ddl/migration-write-holder/scenarios.feature), [reference-migration-runner](requirements/safe-ddl/reference-migration-runner/scenarios.feature) |
| [`req~safe-partitioning~2`](requirements/safe-partitioning/requirement.md) | [partitioning-checker](requirements/safe-partitioning/partitioning-checker/scenarios.feature) |
| [`req~statement-support-catalog~1`](requirements/statement-support-catalog/requirement.md) | [statement-support-checker](requirements/statement-support-catalog/statement-support-checker/scenarios.feature) |
| [`req~submit-write-statements~5`](requirements/submit-write-statements/requirement.md) | [reference-result-forwarder](requirements/submit-write-statements/reference-result-forwarder/scenarios.feature), [write-submitter](requirements/submit-write-statements/write-submitter/scenarios.feature) |

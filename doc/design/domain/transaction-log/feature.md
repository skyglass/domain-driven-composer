# Transaction Log

`feat~transaction-log~1`

Keeps the durable, totally ordered transaction log: appends whole log transactions atomically, acknowledges them after commit, and serves committed entries from a position. It never executes SQL.

Status: proposed

Covers:
- `feat~domain-driven-composer~1`

Needs: req

## Requirements

| Requirement | Scenarios (use case) |
|-------------|----------------------|
| [`req~durable-ordered-transaction-log~2`](requirements/durable-ordered-transaction-log/requirement.md) | [durable-log-appender](requirements/durable-ordered-transaction-log/durable-log-appender/scenarios.feature), [migration-marker-appender](requirements/durable-ordered-transaction-log/migration-marker-appender/scenarios.feature), [migration-script-storer](requirements/durable-ordered-transaction-log/migration-script-storer/scenarios.feature) |
| [`req~global-transactions-keep-acknowledgement-order~2`](requirements/global-transactions-keep-acknowledgement-order/requirement.md) | [acknowledgement-order-keeper](requirements/global-transactions-keep-acknowledgement-order/acknowledgement-order-keeper/scenarios.feature) |
| [`req~log-format~1`](requirements/log-format/requirement.md) | [log-entry-formatter](requirements/log-format/log-entry-formatter/scenarios.feature) |
| [`req~protect-log-data-at-rest~1`](requirements/protect-log-data-at-rest/requirement.md) | [log-data-encryptor](requirements/protect-log-data-at-rest/log-data-encryptor/scenarios.feature) |
| [`req~same-session-values-everywhere~2`](requirements/same-session-values-everywhere/requirement.md) | [session-value-applier](requirements/same-session-values-everywhere/session-value-applier/scenarios.feature), [session-value-checker](requirements/same-session-values-everywhere/session-value-checker/scenarios.feature) |

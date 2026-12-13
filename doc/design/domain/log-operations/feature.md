# Log Operations

`feat~log-operations~1`

Lets operators observe the log and the apply of every target, and lets administrators repair it: view the log status and the apply history, skip a failed log transaction, and measure the service objectives.

Status: proposed

Covers:
- `feat~domain-driven-composer~1`

Needs: req

## Requirements

| Requirement | Scenarios (use case) |
|-------------|----------------------|
| [`req~degraded-operation~1`](requirements/degraded-operation/requirement.md) | [reference-promoter](requirements/degraded-operation/reference-promoter/scenarios.feature), [unavailable-dependency-operator](requirements/degraded-operation/unavailable-dependency-operator/scenarios.feature), [urgency-mode-switcher](requirements/degraded-operation/urgency-mode-switcher/scenarios.feature) |
| [`req~find-and-repair-differences~1`](requirements/find-and-repair-differences/requirement.md) | [divergent-row-repairer](requirements/find-and-repair-differences/divergent-row-repairer/scenarios.feature), [table-difference-finder](requirements/find-and-repair-differences/table-difference-finder/scenarios.feature) |
| [`req~operator-web-ui~2`](requirements/operator-web-ui/requirement.md) | [operator-ui-status-viewer](requirements/operator-web-ui/operator-ui-status-viewer/scenarios.feature) |
| [`req~record-retention~1`](requirements/record-retention/requirement.md) | [old-record-purger](requirements/record-retention/old-record-purger/scenarios.feature) |
| [`req~service-level-objectives~1`](requirements/service-level-objectives/requirement.md) | [service-objective-meter](requirements/service-level-objectives/service-objective-meter/scenarios.feature) |
| [`req~skip-failed-log-entry~2`](requirements/skip-failed-log-entry/requirement.md) | [failed-log-entry-skipper](requirements/skip-failed-log-entry/failed-log-entry-skipper/scenarios.feature), [skipped-entry-applier](requirements/skip-failed-log-entry/skipped-entry-applier/scenarios.feature) |
| [`req~verify-a-database-at-decisive-moments~1`](requirements/verify-a-database-at-decisive-moments/requirement.md) | [decisive-moment-verifier](requirements/verify-a-database-at-decisive-moments/decisive-moment-verifier/scenarios.feature) |
| [`req~view-apply-history~1`](requirements/view-apply-history/requirement.md) | [apply-history-viewer](requirements/view-apply-history/apply-history-viewer/scenarios.feature) |
| [`req~view-log-status~1`](requirements/view-log-status/requirement.md) | [log-status-viewer](requirements/view-log-status/log-status-viewer/scenarios.feature) |
| [`req~view-service-information~1`](requirements/view-service-information/requirement.md) | [service-information-viewer](requirements/view-service-information/service-information-viewer/scenarios.feature) |

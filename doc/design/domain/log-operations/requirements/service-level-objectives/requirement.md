# Service-Level Objectives

`req~service-level-objectives~1`

For every supported deployment profile, the product must document the valid
workload and measurable service-level objectives for client-observed
acknowledgement latency, valid-request availability, leader-failover
recovery, and end-to-end freshness. The metrics, histogram aggregation,
and error-budget alert rules must distinguish deliberate outcomes—such as
admission `429`, no-quorum `503`, and planned maintenance—from unexpected
failures. Production targets are calibrated by repeatable performance
experiments; development and testing profiles state their lower guarantees
explicitly.

Status: proposed

Covers:
- `feat~log-operations~1`

Needs: scn
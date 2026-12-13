@pending
Feature: service-objective-meter
  Operators can assess the service objectives and error-budget burn of a
  deployment profile without treating deliberate outcomes as outages.

  @id:scn~log-operations.service-objective-meter-classifies-outcomes~1
  # Covers: req~service-level-objectives~1
  # Covers: uc~log-operations.service-objective-meter~1
  Scenario: Classify outcomes in a deployment profile's service objectives
    Given deployment profile "production-three-peer" defines its valid workload and targets for acknowledgement latency, valid-request availability, failover recovery, and freshness
    And the profile recorded accepted acknowledgements, an admission response 429, a no-quorum response 503, planned maintenance, and an unexpected server failure
    When an operator views the profile's service-objective dashboard
    Then the acknowledgement latency is calculated from histogram buckets
    And the dashboard shows each deliberate outcome separately from unexpected failures
    And only unexpected failures consume the profile's error budget

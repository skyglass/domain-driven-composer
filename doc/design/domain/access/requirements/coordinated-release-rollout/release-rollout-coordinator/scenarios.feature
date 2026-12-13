@pending
Feature: release-rollout-coordinator
  A release reaches its clients through a rollout that a deployment manager approves.

  @id:scn~access.release-rollout-coordinator-waits-for-approval~1
  # Covers: req~coordinated-release-rollout~1
  # Covers: uc~access.release-rollout-coordinator~1
  Scenario: Wait for approval when every affected client has its new instances waiting
    Given a release affects clients "orders-service" and "billing-service"
    And both clients have new instances waiting, not ready, next to their old ones
    Then the rollout is ready for approval
    And the old instances keep serving until a deployment manager approves it

  @id:scn~access.release-rollout-coordinator-refuses-an-expired-approval~1
  # Covers: req~coordinated-release-rollout~1
  # Covers: uc~access.release-rollout-coordinator~1
  Scenario: Refuse an approval that has expired
    Given a deployment manager approved the rollout of the release longer ago than the approval time limit
    Then the switch does not start
    And the rollout waits for a new approval

  @id:scn~access.release-rollout-coordinator-records-the-unavailable-window~1
  # Covers: req~coordinated-release-rollout~1
  # Covers: uc~access.release-rollout-coordinator~1
  Scenario: Promote the new instances and record the window
    Given a deployment manager approved the rollout
    When the switch has finished
    Then the new instances of every affected client are ready and the old ones get no new traffic
    And the rollout records the window from the start of the switch to the first ready new instance of every client

@pending
Feature: track-long-running-work-as-operations
  Track long-running work as operations: the minimal scenarios of this crosscutting requirement, which
  cover the requirement and no use case.

  @id:scn~log-apply.replay-transaction-log-answers-with-an-operation~1
  # Covers: req~track-long-running-work-as-operations~1
  # Covers: uc~operations.operation-tracker~1
  Scenario: Answer work that outlasts its request with an operation
    Given an administrator is authenticated with role DDC_GATEWAY_OPERATOR
    When the administrator creates a replay target
    Then the answer status is 202 with an operation that is not done
    And the operation is done with the created target as its result once the replay has finished

  @id:scn~log-apply.replay-transaction-log-cancels-an-operation~1
  # Covers: req~track-long-running-work-as-operations~1
  # Covers: uc~operations.operation-tracker~1
  Scenario: Cancel a running operation
    Given a replay operation is running
    When the administrator cancels the operation
    Then the answer comes at once, and the operation stays not done until the replay has stopped
    And the operation ends with the error "OPERATION_CANCELED" and names what it could not remove

  @id:scn~log-apply.replay-transaction-log-answers-an-expired-operation~1
  # Covers: req~track-long-running-work-as-operations~1
  # Covers: uc~operations.operation-tracker~1
  Scenario: Answer an expired operation
    Given a replay operation finished longer ago than the operation expiry time
    When the administrator reads the operation
    Then the answer is a problem detail with reason "OPERATION_EXPIRED"

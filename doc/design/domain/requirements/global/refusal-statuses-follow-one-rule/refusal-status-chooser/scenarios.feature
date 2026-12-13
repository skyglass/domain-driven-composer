@pending
Feature: refusal-statuses-follow-one-rule
  Refusal statuses follow one rule: the minimal scenarios of this crosscutting requirement, which
  cover the requirement and no use case.

  @id:scn~log-operations.skip-failed-log-entry-hides-a-resource-the-caller-may-not-see~1
  # Covers: req~refusal-statuses-follow-one-rule~1
  # Covers: uc~operations.refusal-status-chooser~1
  Scenario: Answer a resource the caller may not see like a missing one
    Given target "subscriber-2" exists, and producer "orders-service" may not see it
    When the producer reads target "subscriber-2"
    Then the answer is a problem detail with status 404, the same as for a target that does not exist

  @id:scn~log-operations.skip-failed-log-entry-refuses-a-change-the-caller-may-not-make~1
  # Covers: req~refusal-statuses-follow-one-rule~1
  # Covers: uc~operations.refusal-status-chooser~1
  Scenario: Refuse a change to a resource the caller may see but not change
    Given an operator may see target "subscriber-2" but not skip its entries
    When the operator skips the failed entry of target "subscriber-2"
    Then the answer is a problem detail with status 403

  @id:scn~log-operations.skip-failed-log-entry-refuses-a-method-the-state-forbids~1
  # Covers: req~refusal-statuses-follow-one-rule~1
  # Covers: uc~operations.refusal-status-chooser~1
  Scenario: Refuse a method that the resource state does not allow
    Given target "subscriber-2" has no failed entry
    When an administrator skips the failed entry of target "subscriber-2"
    Then the answer is a problem detail with status 409

  @id:scn~log-operations.view-service-information-answers-a-too-large-body~1
  # Covers: req~refusal-statuses-follow-one-rule~1
  # Covers: uc~operations.refusal-status-chooser~1
  Scenario: Answer a body that is too large without echoing it
    When the producer sends a request whose body is larger than the server accepts
    Then the answer is a problem detail with status 413
    And the problem detail does not contain the rejected body

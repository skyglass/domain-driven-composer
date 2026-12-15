@pending
Feature: failed-log-entry-skipper
  An administrator skips the log transaction a target is halted at. The skip
  is appended to the log, so every target and every replay skips the same
  transaction.

  Background:
    Given the transaction log head is at position 20
    And target "primary" is "HALTED" at log position 14 with category "REJECTED"

  @id:scn~log-operations.failed-log-entry-skipper-appends-skip~1
  # Covers: req~skip-failed-log-entry~2
  # Covers: uc~log-operations.failed-log-entry-skipper~1
  Scenario: Skip the halted log transaction
    Given administrator "ada" is authenticated with role SGC_GATEWAY_OPERATOR
    When the administrator skips the halted log transaction of target "primary"
    Then the skip response status is 200
    And log position 21 records that administrator "ada" skipped the log transaction at position 14
    And the next apply run for target "primary" does not execute log position 14
    And the apply history shows the skip of log position 14 by "ada"

  @id:scn~log-operations.failed-log-entry-skipper-rejects-target-not-halted~1
  # Covers: req~skip-failed-log-entry~2
  # Covers: uc~log-operations.failed-log-entry-skipper~1
  Scenario: Reject a skip for a target that is not halted
    Given administrator "ada" is authenticated with role SGC_GATEWAY_OPERATOR
    And target "dr" is "APPLYING"
    When the administrator skips the halted log transaction of target "dr"
    Then the skip response status is 409
    And the transaction log head is still at position 20

  @id:scn~log-operations.failed-log-entry-skipper-skips-for-one-target~1
  # Covers: req~skip-failed-log-entry~2
  # Covers: uc~log-operations.failed-log-entry-skipper~1
  Scenario: Skip the halted log transaction only for one target
    Given administrator "ada" is authenticated with role SGC_GATEWAY_OPERATOR
    And target "dr" is "HALTED" at log position 14 while the reference applied it
    When the administrator skips the halted log transaction of target "dr" with scope "TARGET"
    Then the skip response status is 200
    And the transaction log head is still at position 20
    And the next apply run for target "dr" does not execute log position 14
    And target "dr" is marked "DIVERGED" for the tables of log position 14

  @id:scn~log-operations.failed-log-entry-skipper-repeats-safely~1
  # Covers: req~skip-failed-log-entry~2
  # Covers: uc~log-operations.failed-log-entry-skipper~1
  Scenario: Repeat a skip after a lost response
    Given administrator "ada" is authenticated with role SGC_GATEWAY_OPERATOR
    And target "primary" was halted at log position 12, and the administrator skipped log position 12
    And target "primary" is halted at log position 15
    When the administrator skips log position 12 of target "primary" again
    Then the skip response status is 200
    And log position 15 was not skipped

  @id:scn~log-operations.failed-log-entry-skipper-rejects-other-position~1
  # Covers: req~skip-failed-log-entry~2
  # Covers: uc~log-operations.failed-log-entry-skipper~1
  Scenario: Reject a skip of a position the target is not halted at
    Given administrator "ada" is authenticated with role SGC_GATEWAY_OPERATOR
    And target "primary" is halted at log position 15
    When the administrator skips log position 14 of target "primary"
    Then the skip response status is 409
    And log position 15 was not skipped

@pending
Feature: log-status-viewer
  An operator sees the log head and how far every target has applied it,
  with the same answer from every service instance.

  @id:scn~log-operations.log-status-viewer-shows-every-target~1
  # Covers: req~view-log-status~1
  # Covers: uc~log-operations.log-status-viewer~1
  Scenario: Show the status of every target from any instance
    Given the transaction log head is at position 120
    And target "primary" has applied position 118 and its oldest unapplied entry was accepted 7 seconds ago
    And instance "api-2" is the apply master
    And target "dr" is "HALTED" at log position 91 with category "REJECTED" and error code "42000"
    And operator "olga" is authenticated with role SGC_GATEWAY_OPERATOR
    When the operator requests the log status through instance "api-1"
    Then the log status shows head position 120
    And the log status shows target "primary" "APPLYING" at applied position 118 with a lag of 2 and an oldest unapplied age of 7 seconds, applied by "api-2"
    And the log status shows target "dr" "HALTED" at log position 91 with category "REJECTED" and error code "42000"
    And the operator gets the same log status through instance "api-2"

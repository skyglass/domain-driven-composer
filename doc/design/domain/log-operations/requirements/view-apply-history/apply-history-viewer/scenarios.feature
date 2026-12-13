@pending
Feature: apply-history-viewer
  An operator reviews recent apply runs, failures, and skips without seeing
  SQL text, parameters, or credentials.

  Background:
    Given operator "olga" is authenticated with role DDC_GATEWAY_OPERATOR

  @id:scn~log-operations.apply-history-viewer-lists-newest-first~1
  # Covers: req~view-apply-history~1
  # Covers: uc~log-operations.apply-history-viewer~1
  Scenario: List apply runs, failures, and skips newest first
    Given target "primary" applied log positions 11 to 13 in run "R1"
    And target "primary" halted at log position 14 with category "REJECTED" in run "R2"
    And administrator "ada" skipped the log transaction at position 14
    When the operator requests the apply history
    Then the apply history lists the skip, then "R2", then "R1"
    And the skip entry shows target "primary", log position 14, and actor "ada"
    And the entry for "R2" shows target "primary", log position 14, outcome "HALTED", and category "REJECTED"
    And the entry for "R1" shows target "primary", log positions 11 to 13, 3 transactions, and outcome "APPLIED"

  @id:scn~log-operations.apply-history-viewer-hides-sensitive-content~1
  # Covers: req~view-apply-history~1
  # Covers: uc~log-operations.apply-history-viewer~1
  Scenario: Show apply runs without SQL text or parameters
    Given target "primary" applied "UPDATE SALES.ORDERS SET SECRET_NOTE = ?" with parameter VARCHAR "top secret"
    When the operator requests the apply history
    Then the apply history contains an entry with outcome "APPLIED"
    And the apply history response contains neither "SECRET_NOTE" nor "top secret"

  @id:scn~log-operations.apply-history-viewer-rebuilds-projection~1
  # Covers: req~view-apply-history~1
  # Covers: uc~log-operations.apply-history-viewer~1
  Scenario: Rebuild a lost apply-history projection
    Given target "primary" applied log positions 11 to 13 in run "R1"
    And administrator "ada" skipped the log transaction at position 14
    And the apply-history projection was deleted after its event publications were retained no longer
    When an administrator rebuilds the apply-history projection
    Then the apply history lists the skip and "R1" exactly once, newest first
    And the rebuilt history contains no SQL text, parameters, or credentials

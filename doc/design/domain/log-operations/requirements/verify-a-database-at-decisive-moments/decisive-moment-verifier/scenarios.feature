@pending
Feature: decisive-moment-verifier
  A database is compared with the reference at the moments when a difference would matter most.

  @id:scn~log-operations.decisive-moment-verifier-verifies-a-new-subscriber~1
  # Covers: req~verify-a-database-at-decisive-moments~1
  # Covers: uc~log-operations.decisive-moment-verifier~1
  Scenario: Verify a subscriber when its baseline is finished
    Given subscriber "subscriber-2" finished its baseline
    Then its tables are compared with the reference before it applies the log as a subscriber

  @id:scn~log-operations.decisive-moment-verifier-holds-a-promotion-until-the-check-passes~1
  # Covers: req~verify-a-database-at-decisive-moments~1
  # Covers: uc~log-operations.decisive-moment-verifier~1
  Scenario: Hold a planned promotion until the comparison passes
    Given an administrator plans to promote subscriber "subscriber-2" to reference
    And table SALES.ORDERS on "subscriber-2" differs from the reference
    Then the promotion waits
    And SALES.ORDERS on "subscriber-2" is blocked and its repair from the reference starts

  @id:scn~log-operations.decisive-moment-verifier-marks-a-former-reference-for-a-new-baseline~1
  # Covers: req~verify-a-database-at-decisive-moments~1
  # Covers: uc~log-operations.decisive-moment-verifier~1
  Scenario: Mark the former reference after a failover
    Given the reference failed and subscriber "subscriber-2" was promoted
    When the former reference is reachable again
    Then it is shown with the state "NEEDS_REBASELINE"

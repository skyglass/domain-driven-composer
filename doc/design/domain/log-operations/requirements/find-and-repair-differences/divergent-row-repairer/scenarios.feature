@pending
Feature: divergent-row-repairer
  A blocked table of a subscriber is repaired from the reference through a repair entry for that subscription, and
  takes transactions again once checksums prove it equal.

  Background:
    Given target "primary" is the reference database and target "dr" subscribes to it
    And table SALES.ORDERS on "dr" is blocked as "DIVERGED" after log position 40

  @id:scn~log-operations.divergent-row-repairer-repairs-a-blocked-table-from-the-reference~1
  # Covers: req~find-and-repair-differences~1
  # Covers: uc~log-operations.divergent-row-repairer~1
  Scenario: Repair a blocked table from the reference and unblock it
    When the repair of SALES.ORDERS on "dr" runs
    Then the log holds a repair entry for "dr" with the reference's rows at one position
    And "dr" applies it, a check proves SALES.ORDERS equal, and the table takes transactions again
    And the transactions that waited behind it are applied in order

  @id:scn~log-operations.divergent-row-repairer-keeps-a-table-blocked-when-the-repair-does-not-prove-it~1
  # Covers: req~find-and-repair-differences~1
  # Covers: uc~log-operations.divergent-row-repairer~1
  Scenario: Keep a table blocked when the check after its repair still differs
    When the repair of SALES.ORDERS on "dr" runs, and the check after it still differs
    Then SALES.ORDERS on "dr" stays blocked, and an administrator is alerted

  @id:scn~log-operations.divergent-row-repairer-ignores-a-repair-for-another-subscription~1
  # Covers: req~find-and-repair-differences~1
  # Covers: uc~log-operations.divergent-row-repairer~1
  Scenario: Ignore a repair entry meant for another subscription
    Given target "archive" also subscribes to the reference
    When "archive" reaches the repair entry for "dr"
    Then "archive" changes nothing

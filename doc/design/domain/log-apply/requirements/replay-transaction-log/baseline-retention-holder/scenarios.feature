@pending
Feature: baseline-retention-holder
  Hold retention at a replay baseline.

  @id:scn~transaction-log.baseline-retention-holder-holds-retention-at-the-baseline~1
  # Covers: req~replay-transaction-log~3
  # Covers: uc~transaction-log.baseline-retention-holder~1
  Scenario: Hold retention at a replay baseline
    Given target "analytics" is registered with baseline log position 100
    When retention would delete the segment holding log position 100
    Then the segment is kept until the replay reaches its end

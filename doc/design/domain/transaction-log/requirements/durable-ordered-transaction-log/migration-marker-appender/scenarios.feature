@pending
Feature: migration-marker-appender
  Append a marker for every script that ran.

  @id:scn~transaction-log.migration-marker-appender-appends-a-marker-per-script~1
  # Covers: req~durable-ordered-transaction-log~2
  # Covers: uc~transaction-log.migration-marker-appender~1
  Scenario: Append a marker for every script that ran
    Given scripts "V1__orders.sql" and "V2__items.sql" ran on the reference database
    When the markers are appended
    Then the log holds one marker for each of the two scripts

@pending
Feature: aggregate-state-reader
  An analyst must be able to read the events, the current state, and the state as of any past time of every aggregate with plain SQL of the database, through the gateway, with any SQL tool and no API of the product.

  @id:scn~composition.aggregate-state-reader-reads-the-current-state-with-sql~1
  # Covers: req~query-aggregate-state-with-sql~1
  # Covers: uc~composition.aggregate-state-reader~1
  Scenario: Read the current state with SQL
    Given account "acc-42" was opened with balance 120 and frozen
    When the analyst runs "SELECT balance, status FROM account_state WHERE account_id = 'acc-42'" through the gateway
    Then the result is balance 120 and status "FROZEN"

  @id:scn~composition.aggregate-state-reader-reads-the-state-as-of-a-time-with-sql~1
  # Covers: req~query-aggregate-state-with-sql~1
  # Covers: uc~composition.aggregate-state-reader~1
  Scenario: Read the state as of a time with SQL
    Given account "acc-42" was opened at 10:00 and frozen at 11:00
    When the analyst reads the state of account "acc-42" as of 10:30 with SQL on the validity period
    Then the result has status "OPEN"

  @id:scn~composition.aggregate-state-reader-joins-events-and-state-for-analysis~1
  # Covers: req~query-aggregate-state-with-sql~1
  # Covers: uc~composition.aggregate-state-reader~1
  Scenario: Join events and state for analysis
    Given several accounts were opened and frozen
    When the analyst counts the "MoneyTransferred" events per day with SQL on the event table
    Then the result has one row per day with the number of transfers

@pending
Feature: credit-interest-on-a-durable-deadline
  Month-end interest must be credited by a deadline that each account schedules for itself, once, even when nodes restart.

  @component
  @id:scn~rewind-bank.credits-month-end-interest-once-across-a-node-restart~1
  # Covers: req~rewind-bank.credit-interest-on-a-durable-deadline~1
  Scenario: Credits Month End Interest Once Across a Node Restart
    Given "acc-42" scheduled "month-end-interest" for the 1st at 00:00
    When the node that owns "acc-42" restarts at 23:59 on the last day
    Then "InterestCredited" is stored once, and the next month's deadline is scheduled

  @integration
  @id:scn~rewind-bank.times-out-a-stuck-transfer~1
  # Covers: req~rewind-bank.credit-interest-on-a-durable-deadline~1
  Scenario: Times Out a Stuck Transfer
    Given transfer "t-5" scheduled "transfer-timeout" for 10 minutes and its credit never arrives
    When the deadline fires
    Then "t-5" fails and the debit is undone

  @integration
  @id:scn~rewind-bank.shows-the-scheduled-interest-as-of-a-time~1
  # Covers: req~rewind-bank.credit-interest-on-a-durable-deadline~1
  Scenario: Shows the Scheduled Interest as of a Time
    When the analyst reads the deadlines of "acc-42" as of the last day at 12:00
    Then "month-end-interest" is scheduled for the 1st at 00:00

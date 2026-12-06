@pending
Feature: credit-interest
  Interest must be computed from the balance at the moment it is credited, so that its amount depends on every earlier event.

  @domain
  @id:scn~rewind-bank.credits-interest-on-the-balance-at-the-time~1
  # Covers: req~rewind-bank.credit-interest~1
  Scenario: Credits Interest on the Balance at the Time
    Given account "acc-42" has a balance of 50 after a deposit of 100 and a transfer of 50
    When the bank credits 10% interest to "acc-42"
    Then "acc-42" has event "InterestCredited" with 5 and a balance of 55

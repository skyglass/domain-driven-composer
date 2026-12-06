@pending
Feature: save-every-change-as-events
  Every change of an account must be saved as events and derived state in one transaction through the gateway, with no SQL written by the bank's developers.

  @integration @component
  @id:scn~rewind-bank.saves-a-deposit-in-one-transaction~1
  # Covers: req~rewind-bank.save-every-change-as-events~1
  Scenario: Saves a Deposit in One Transaction
    When "bank-app" deposits 100 to "acc-42" through the gateway
    Then "account_event" has one more row, "account_state" shows 100, and both carry the same transaction

  @integration
  @id:scn~rewind-bank.refuses-a-concurrent-change-of-the-same-account~1
  # Covers: req~rewind-bank.save-every-change-as-events~1
  Scenario: Refuses a Concurrent Change of the Same Account
    Given two instances of "bank-app" loaded "acc-42" at version 3
    When both withdraw 10 at the same moment
    Then one withdrawal is saved as version 4 and the other is refused with a stale expected version and retried

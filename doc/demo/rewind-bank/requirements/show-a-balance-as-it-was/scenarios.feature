@pending
Feature: show-a-balance-as-it-was
  Anyone with read access must be able to see an account, a transfer, or every balance as it was at any past time, with SQL or with a replay.

  @integration @component
  @id:scn~rewind-bank.shows-the-balance-before-tuesdays-transfer-with-sql~1
  # Covers: req~rewind-bank.show-a-balance-as-it-was~1
  Scenario: Shows the Balance Before Tuesdays Transfer with Sql
    Given "acc-42" received 100 on Monday and sent 50 on Tuesday at 10:00
    When the analyst reads "account_state" where "valid" contains Tuesday 09:59
    Then the balance is 100

  @domain @integration
  @id:scn~rewind-bank.shows-the-balance-before-tuesdays-transfer-by-replay~1
  # Covers: req~rewind-bank.show-a-balance-as-it-was~1
  Scenario: Shows the Balance Before Tuesdays Transfer by Replay
    Given the same history
    When "bank-app" replays "acc-42" up to Tuesday 09:59
    Then the account it gets has a balance of 100 and version 2

  @integration
  @id:scn~rewind-bank.shows-every-balance-at-the-end-of-a-day~1
  # Covers: req~rewind-bank.show-a-balance-as-it-was~1
  Scenario: Shows Every Balance at the End of a Day
    Given many accounts changed during Tuesday
    When the analyst reads "account_pit" at the end of Tuesday
    Then every balance equals the one answered from the validity periods

  @integration
  @id:scn~rewind-bank.shows-a-transfer-as-it-was-while-it-ran~1
  # Covers: req~rewind-bank.show-a-balance-as-it-was~1
  Scenario: Shows a Transfer as it Was While it Ran
    Given transfer "t-2" was requested at 10:00 and failed at 10:01
    When the analyst reads transfer "t-2" as of 10:00:30
    Then its status is "requested" and "acc-42" shows the debit

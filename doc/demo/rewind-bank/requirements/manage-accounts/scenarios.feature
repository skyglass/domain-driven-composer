@pending
Feature: manage-accounts
  A customer must be able to open an account, deposit, and withdraw, and an account's balance must never go below zero.

  @domain @integration
  @id:scn~rewind-bank.opens-an-account-and-deposits~1
  # Covers: req~rewind-bank.manage-accounts~1
  Scenario: Opens an Account and Deposits
    Given customer "anna" has no account
    When "bank-app" opens account "acc-42" for "anna" and deposits 100
    Then account "acc-42" has events "AccountOpened" and "MoneyDeposited" and a balance of 100

  @domain @integration
  @id:scn~rewind-bank.refuses-a-withdrawal-that-would-overdraw~1
  # Covers: req~rewind-bank.manage-accounts~1
  Scenario: Refuses a Withdrawal that Would Overdraw
    Given account "acc-42" has a balance of 30
    When "bank-app" withdraws 50 from "acc-42"
    Then the withdrawal is refused with error code "E-DEMO-1" and a mitigation
    And no event is stored

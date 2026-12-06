@pending
Feature: read-the-bank-fast
  Every read of the bank (a customer's balance, a card's status, a statement, a report) must be answered from generated current, history, or typed event tables, without parsing events or replaying them.

  @integration
  @id:scn~rewind-bank.reads-a-balance-by-one-row~1
  # Covers: req~rewind-bank.read-the-bank-fast~1
  Scenario: Reads a Balance by One Row
    Given "acc-42" has 10,000 events
    When "bank-app" reads its balance from "account_current"
    Then one row is read by primary key

  @domain @integration
  @id:scn~rewind-bank.reads-the-cards-of-an-account~1
  # Covers: req~rewind-bank.read-the-bank-fast~1
  Scenario: Reads the Cards of an Account
    Given "anna" has card "card-1" active and card "card-2" blocked on "acc-42"
    Then "account_card_current" lists both with their status, and "account_card_state" shows when "card-2" was blocked

  @component
  @id:scn~rewind-bank.reports-deposits-per-day-from-a-typed-view~1
  # Covers: req~rewind-bank.read-the-bank-fast~1
  Scenario: Reports Deposits Per Day from a Typed View
    When the analyst sums "amount" of "account_money_deposited" per day in CloudBeaver
    Then the totals equal the deposits, and the query runs on "pg-replica"

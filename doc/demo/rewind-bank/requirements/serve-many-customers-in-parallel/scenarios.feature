@pending
Feature: serve-many-customers-in-parallel
  The bank must serve many customers in parallel from several stateless application instances and one gateway, without a lost update and with the totals preserved.

  @integration
  @id:scn~rewind-bank.keeps-the-total-of-parallel-transfers~1
  # Covers: req~rewind-bank.serve-many-customers-in-parallel~1
  Scenario: Keeps the Total of Parallel Transfers
    Given 100 accounts with 1000 each
    When two instances of "bank-app" run 10,000 random transfers in parallel
    Then the total of all balances is still 100,000 and every account's state equals the replay of its events

  @integration
  @id:scn~rewind-bank.shares-the-account-summary-across-instances~1
  # Covers: req~rewind-bank.serve-many-customers-in-parallel~1
  Scenario: Shares the Account Summary Across Instances
    Given two instances run processor "account-summary"
    When 1,000 events arrive
    Then each event is handled once, in order within its account, by the instance that claimed its segment

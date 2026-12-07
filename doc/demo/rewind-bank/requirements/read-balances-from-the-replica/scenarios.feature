@pending
Feature: read-balances-from-the-replica
  Balance reads must be able to scale out to the replica while every customer still sees their own latest change.

  @component
  @id:scn~rewind-bank.reads-a-report-from-the-replica~1
  # Covers: req~rewind-bank.read-balances-from-the-replica~1
  Scenario: Reads a Report from the Replica
    When the analyst sums all balances outside a transaction
    Then the query runs on "pg-replica"

  @component
  @id:scn~rewind-bank.reads-its-own-deposit~1
  # Covers: req~rewind-bank.read-balances-from-the-replica~1
  Scenario: Reads its Own Deposit
    Given "bank-app" just deposited to "acc-42" and the replica is behind
    When the same session reads "acc-42"
    Then it runs on the reference and shows the deposit

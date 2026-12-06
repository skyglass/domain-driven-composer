@pending
Feature: transfer-money-between-customers
  A customer must be able to move money to another customer's account; the debit and the credit either both happen or neither does.

  @domain @integration @component
  @id:scn~rewind-bank.completes-a-transfer~1
  # Covers: req~rewind-bank.transfer-money-between-customers~1
  Scenario: Completes a Transfer
    Given account "acc-42" has a balance of 100 and account "acc-7" a balance of 0
    When "bank-app" transfers 50 from "acc-42" to "acc-7"
    Then transfer "t-1" is completed, "acc-42" has 50, and "acc-7" has 50

  @integration
  @id:scn~rewind-bank.coordinates-a-transfer-with-a-process-manager~1
  # Covers: req~rewind-bank.transfer-money-between-customers~1
  Scenario: Coordinates a Transfer with a Process Manager
    Given process manager "TransferProcess" associates by "transferId"
    When "bank-app" transfers 50 from "acc-42" to "acc-7" and the instance that started it stops
    Then another instance completes transfer "t-1", and the process's events can be read as of any time

  @domain @integration
  @id:scn~rewind-bank.fails-a-transfer-and-undoes-the-debit~1
  # Covers: req~rewind-bank.transfer-money-between-customers~1
  Scenario: Fails a Transfer and Undoes the Debit
    Given account "acc-42" has a balance of 100 and account "acc-9" does not exist
    When "bank-app" transfers 50 from "acc-42" to "acc-9"
    Then transfer "t-2" has events "TransferRequested", "MoneyWithdrawn", "MoneyDeposited" back to "acc-42", and "TransferFailed"
    And "acc-42" has 100

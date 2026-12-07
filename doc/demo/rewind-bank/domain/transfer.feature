@pending @domain
Feature: Transfer
  A movement of money from one account to another, with its own lifecycle: requested, completed, or failed.

  @id:scn~rewind-bank.transfer-completes-after-debit-and-credit~1
  # Covers: dom~rewind-bank.transfer~1
  Scenario: Transfer Completes After Debit and Credit
    Given transfer "t-1" debited "acc-42"
    When "acc-7" is credited
    Then "t-1" is completed

  @id:scn~rewind-bank.transfer-undoes-the-debit-when-the-credit-fails~1
  # Covers: dom~rewind-bank.transfer~1
  Scenario: Transfer Undoes the Debit When the Credit Fails
    Given transfer "t-2" debited "acc-42"
    When the credit of "acc-9" fails
    Then "acc-42" is credited back and "t-2" is failed

  @id:scn~rewind-bank.transfer-refuses-the-same-source-and-target~1
  # Covers: dom~rewind-bank.transfer~1
  Scenario: Transfer Refuses the Same Source and Target
    When a transfer from "acc-42" to "acc-42" is requested
    Then it is refused with error code "E-DEMO-3"

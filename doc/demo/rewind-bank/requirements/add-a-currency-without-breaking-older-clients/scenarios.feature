@pending
Feature: add-a-currency-without-breaking-older-clients
  Version 2 of the bank must add a currency to every amount without breaking a client or a reader of version 1.

  @domain @integration
  @id:scn~rewind-bank.reads-version-1-deposits-in-version-2~1
  # Covers: req~rewind-bank.add-a-currency-without-breaking-older-clients~1
  Scenario: Reads Version 1 Deposits in Version 2
    Given deposits stored as "MoneyDeposited" version 1
    When "bank-app" version 2 loads "acc-42"
    Then the upcaster gives each deposit the currency "EUR"

  @component
  @id:scn~rewind-bank.accepts-a-version-1-feed-message~1
  # Covers: req~rewind-bank.add-a-currency-without-breaking-older-clients~1
  Scenario: Accepts a Version 1 Feed Message
    When "payments-feed" still sends version 1 messages after the bank moved to version 2
    Then each is stored with the currency "EUR"

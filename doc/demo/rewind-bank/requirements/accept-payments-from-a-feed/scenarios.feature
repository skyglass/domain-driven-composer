@pending
Feature: accept-payments-from-a-feed
  A second client, "payments-feed", must be able to deposit by sending event-sourcing messages that the gateway translates into the same SQL a repository writes.

  @component
  @id:scn~rewind-bank.deposits-from-a-feed-message~1
  # Covers: req~rewind-bank.accept-payments-from-a-feed~1
  Scenario: Deposits from a Feed Message
    When "payments-feed" sends a "MoneyDeposited" message of 30 for "acc-42" at expected version 4
    Then "acc-42" has version 5 and balance plus 30, recorded with source "payments-feed" and path "message"

  @component
  @id:scn~rewind-bank.ignores-a-repeated-feed-message~1
  # Covers: req~rewind-bank.accept-payments-from-a-feed~1
  Scenario: Ignores a Repeated Feed Message
    When "payments-feed" sends the same message with the same idempotency key twice
    Then one event is stored and both sends are answered as successful

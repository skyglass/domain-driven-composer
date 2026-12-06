@pending
Feature: read-model-generator
  Every aggregate root and every entity inside it (`@AggregateMember`, `@EntityId`) must be readable with plain SQL from generated tables written in the events' transaction: a current table with one row per root or entity for fast point reads, a history table with the validity period of every state, and a typed view per event type with one column per payload field, each with the indexes its reads need, so that read-only and analytical queries never parse event payloads or replay events.

  @id:scn~composition.read-model-generator-reads-the-current-state-by-identity~1
  # Covers: req~read-current-state-and-history-efficiently~1
  # Covers: uc~composition.read-model-generator~1
  Scenario: Read the current state by identity
    Given account "acc-42" has 10,000 events
    When the client reads "acc-42" from "account_current"
    Then one row is read by its primary key, with the balance after the last event

  @id:scn~composition.read-model-generator-reads-an-entity-of-an-aggregate~1
  # Covers: req~read-current-state-and-history-efficiently~1
  # Covers: uc~composition.read-model-generator~1
  Scenario: Read an entity of an aggregate
    Given account "acc-42" has cards "card-1" (active) and "card-2" (blocked)
    When the analyst reads "account_card_current" for "acc-42"
    Then both cards are listed with their status, and "account_card_state" holds each status with its validity period

  @id:scn~composition.read-model-generator-reads-events-from-a-typed-view~1
  # Covers: req~read-current-state-and-history-efficiently~1
  # Covers: uc~composition.read-model-generator~1
  Scenario: Read events from a typed view
    When the analyst sums "amount" of view "account_money_deposited" per day
    Then the result equals the sum over the payloads of the "MoneyDeposited" events, without parsing JSON in the query

  @id:scn~composition.read-model-generator-reads-the-history-as-of-a-time~1
  # Covers: req~read-current-state-and-history-efficiently~1
  # Covers: uc~composition.read-model-generator~1
  Scenario: Read the history as of a time
    When the analyst reads "account_state" where "valid" contains a past time
    Then each account appears once, with the state valid then, served by a range index

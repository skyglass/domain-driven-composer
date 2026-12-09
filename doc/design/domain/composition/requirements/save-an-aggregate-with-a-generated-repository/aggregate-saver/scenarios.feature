@pending
Feature: aggregate-saver
  A client application must save an aggregate through its generated domain repository: its new events are appended to its stream at the next versions, with their JSON payload, and its state row is written, in one transaction; a save based on another version than the stream's is refused without writing anything, and a repeated save with the same idempotency key stores nothing new and gives the same answer.

  @id:scn~composition.aggregate-saver-appends-events-and-writes-state-in-one-transaction~1
  # Covers: req~save-an-aggregate-with-a-generated-repository~1
  # Covers: uc~composition.aggregate-saver~1
  Scenario: Append the events and write the state in one transaction
    Given account "acc-42" does not exist
    When the client application places account "acc-42" with balance 120 through the generated repository
    Then stream "acc-42" holds event "AccountOpened" at version 1 with payload {"balance": 120}
    And the state of account "acc-42" has balance 120 and version 1

  @id:scn~composition.aggregate-saver-refuses-a-save-based-on-an-old-version~1
  # Covers: req~save-an-aggregate-with-a-generated-repository~1
  # Covers: uc~composition.aggregate-saver~1
  Scenario: Refuse a save based on an old version
    Given stream "acc-42" is at version 3
    When the client application saves account "acc-42" with expected version 2
    Then the save is refused as a concurrency conflict that names the expected and the current version
    And stream "acc-42" is still at version 3

  @id:scn~composition.aggregate-saver-stores-a-repeated-save-once~1
  # Covers: req~save-an-aggregate-with-a-generated-repository~1
  # Covers: uc~composition.aggregate-saver~1
  Scenario: Store a repeated save once
    Given the client application saved account "acc-42" with idempotency key "k-1"
    When it saves the same change again with idempotency key "k-1"
    Then stream "acc-42" holds the events of that change once
    And the second save answers as the first

  @id:scn~composition.aggregate-saver-leaves-nothing-behind-when-a-save-fails~1
  # Covers: req~save-an-aggregate-with-a-generated-repository~1
  # Covers: uc~composition.aggregate-saver~1
  Scenario: Leave nothing behind when a save fails
    Given stream "acc-42" is at version 1
    And the second event of the next save fails to be stored
    When the client application saves two new events of account "acc-42" with idempotency key "k-2"
    Then the save fails
    And stream "acc-42" is still at version 1 with no new event, no new state, no outbox row, and no idempotency key "k-2"
    When it saves the same change again with idempotency key "k-2"
    Then stream "acc-42" holds the events of that change once, at versions 2 and 3

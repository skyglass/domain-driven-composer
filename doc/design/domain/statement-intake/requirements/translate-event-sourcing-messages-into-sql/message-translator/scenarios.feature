@pending
Feature: message-translator
  A client that does not use the generated repositories must be able to send an event-sourcing message (the aggregate, its identity, the expected version, an idempotency key, and the events with their versions and data, as JSON) through the database protocol or the REST API; the gateway must validate it against the published domain schema and run the same SQL of the dialect that the generated repository runs, with the same answers and refusals.

  @id:scn~statement-intake.message-translator-stores-a-message-as-the-generated-repository-does~1
  # Covers: req~translate-event-sourcing-messages-into-sql~1
  # Covers: uc~statement-intake.message-translator~1
  Scenario: Store a message as the generated repository does
    Given the domain schema of aggregate "account" is published to the gateway
    When a client sends the message {"aggregate": "account", "id": "acc-9", "expectedVersion": 0, "events": [{"type": "AccountOpened", "version": 1, "data": {"balance": 0}}]}
    Then stream "acc-9" and the state of account "acc-9" hold the same rows as a save through the generated repository

  @id:scn~statement-intake.message-translator-refuses-a-message-that-does-not-fit-the-schema~1
  # Covers: req~translate-event-sourcing-messages-into-sql~1
  # Covers: uc~statement-intake.message-translator~1
  Scenario: Refuse a message that does not fit the domain schema
    When a client sends a message with event "AccountOpened" and the unknown field "colour"
    Then the message is refused with an error code that names the event and the field, and nothing is stored

  @id:scn~statement-intake.message-translator-refuses-a-message-based-on-an-old-version~1
  # Covers: req~translate-event-sourcing-messages-into-sql~1
  # Covers: uc~statement-intake.message-translator~1
  Scenario: Refuse a message based on an old version
    Given stream "acc-9" is at version 2
    When a client sends a message for "acc-9" with expected version 1
    Then the message is refused as a concurrency conflict, as the generated repository refuses it

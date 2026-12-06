@pending
Feature: domain-schema-publisher
  A client that does not use the generated repositories must be able to send an event-sourcing message (the aggregate, its identity, the expected version, an idempotency key, and the events with their versions and data, as JSON) through the database protocol or the REST API; the gateway must validate it against the published domain schema and run the same SQL of the dialect that the generated repository runs, with the same answers and refusals.

  @id:scn~statement-intake.domain-schema-publisher-publishes-a-compatible-domain-schema~1
  # Covers: req~translate-event-sourcing-messages-into-sql~1
  # Covers: uc~statement-intake.domain-schema-publisher~1
  Scenario: Publish a compatible domain schema
    When the developer publishes the domain schema of the bank application to the gateway
    Then the gateway accepts messages of its aggregates, and the publication is an event of the gateway's configuration

  @id:scn~statement-intake.domain-schema-publisher-refuses-a-breaking-domain-schema~1
  # Covers: req~translate-event-sourcing-messages-into-sql~1
  # Covers: uc~statement-intake.domain-schema-publisher~1
  Scenario: Refuse a breaking domain schema
    Given version 1 of the domain schema is published
    When the developer publishes version 2 that removes field "balance" without an upcast
    Then the publication is refused with the compatibility error the build gives

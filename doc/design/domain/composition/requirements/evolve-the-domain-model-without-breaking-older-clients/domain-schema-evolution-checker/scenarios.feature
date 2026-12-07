@pending
Feature: domain-schema-evolution-checker
  A change of the domain model must never break a client that still sends an older version of an event or a command: the build compares the new domain schema with the previous one and refuses a breaking change that has no declared upcast, and a repository loads every older event version as the current one.

  @id:scn~composition.domain-schema-evolution-checker-accepts-a-new-optional-field~1
  # Covers: req~evolve-the-domain-model-without-breaking-older-clients~1
  # Covers: uc~composition.domain-schema-evolution-checker~1
  Scenario: Accept a new optional field
    Given the previous domain schema has event "AccountOpened" version 1 with field "balance"
    When the developer adds the optional field "currency" with default "EUR" as version 2
    Then the build accepts the new domain schema

  @id:scn~composition.domain-schema-evolution-checker-refuses-a-removed-field-without-upcast~1
  # Covers: req~evolve-the-domain-model-without-breaking-older-clients~1
  # Covers: uc~composition.domain-schema-evolution-checker~1
  Scenario: Refuse a removed field without an upcast
    Given the previous domain schema has event "AccountOpened" version 1 with field "balance"
    When the developer removes field "balance" without declaring an upcast
    Then the build fails with a compatibility error that names "AccountOpened.total" and asks for an upcast

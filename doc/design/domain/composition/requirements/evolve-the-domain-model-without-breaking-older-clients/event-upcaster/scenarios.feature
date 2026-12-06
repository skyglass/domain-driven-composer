@pending
Feature: event-upcaster
  A change of the domain model must never break a client that still sends an older version of an event or a command: the build compares the new domain schema with the previous one and refuses a breaking change that has no declared upcast, and a repository loads every older event version as the current one.

  @id:scn~composition.event-upcaster-loads-an-older-event-version-as-the-current-one~1
  # Covers: req~evolve-the-domain-model-without-breaking-older-clients~1
  # Covers: uc~composition.event-upcaster~1
  Scenario: Load an older event version as the current one
    Given stream "acc-42" holds "AccountOpened" version 1 with balance 120
    And version 2 adds field "currency" with default "EUR"
    When the client application of version 2 loads account "acc-42"
    Then the account has balance 120 and currency "EUR"

  @id:scn~composition.event-upcaster-keeps-an-older-client-working~1
  # Covers: req~evolve-the-domain-model-without-breaking-older-clients~1
  # Covers: uc~composition.event-upcaster~1
  Scenario: Keep an older client working
    Given the domain schema is at version 2
    When a client application of version 1 places account "acc-43"
    Then the save succeeds and the state of account "acc-43" has currency "EUR"

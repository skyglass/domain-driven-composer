@pending
Feature: event-source-recorder
  Every stored event must name its record source: the client, the login role, and the path it came by (a generated repository or an event-sourcing message), so that an analyst can tell with SQL where each fact came from.

  @id:scn~composition.event-source-recorder-records-the-source-of-a-save-and-of-a-message~1
  # Covers: req~record-the-source-of-every-event~1
  # Covers: uc~composition.event-source-recorder~1
  Scenario: Record the source of a save and of a message
    Given "bank-app" deposits 100 to account "acc-42" through the generated repository
    And "payments-feed" sends a deposit of 30 to account "acc-42" as an event-sourcing message
    When the analyst reads the events of "acc-42" with SQL
    Then the first deposit has record source "bank-app", role "bank_app", and path "repository"
    And the second has record source "payments-feed", role "payments_feed", and path "message"

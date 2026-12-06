@pending
Feature: aggregate-table-generator
  The build must generate, in the dialect of the chosen database plugin, a Flyway migration that creates the event table (partitioned by the time an event is recorded), the state table with one typed column per field and the validity period of every state, and the outbox of each aggregate, so that the developer writes no DDL.

  @id:scn~composition.aggregate-table-generator-generates-the-event-state-and-outbox-tables~1
  # Covers: req~generate-the-tables-of-an-aggregate~1
  # Covers: uc~composition.aggregate-table-generator~1
  Scenario: Generate the event, state, and outbox tables of an aggregate
    Given the domain schema of aggregate "account" with field "balance" of type "DECIMAL(12,2)"
    And the database plugin "postgresql" is chosen
    When the developer builds the application
    Then a migration creates the event table "account_event" partitioned by the time an event is recorded
    And it creates the state table "account_state" with column "balance" of type "numeric(12,2)" and a validity period
    And it creates the outbox "account_outbox"

  @id:scn~composition.aggregate-table-generator-refuses-a-build-without-a-database-plugin~1
  # Covers: req~generate-the-tables-of-an-aggregate~1
  # Covers: uc~composition.aggregate-table-generator~1
  Scenario: Refuse a build without a database plugin
    Given no database plugin is chosen
    When the developer builds the application
    Then the build fails with an error that lists the available database plugins

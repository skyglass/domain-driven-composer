Feature: aggregate-table-generator
  The build must generate, in the dialect of the chosen database plugin, a Flyway migration that creates the event table (partitioned by the time an event is recorded), the state table with one typed column per field and the validity period of every state, and the outbox of each aggregate, so that the developer writes no DDL.

  @id:scn~composition.aggregate-table-generator-generates-the-event-state-and-outbox-tables~1
  # Covers: req~generate-the-tables-of-an-aggregate~1
  # Covers: uc~composition.aggregate-table-generator~1
  # Needs: at
  Scenario: Generate the event, state, and outbox tables of an aggregate
    Given the domain schema of aggregate "account" with field "balance" of type "DECIMAL(12,2)"
    And the database plugin "postgresql" is chosen
    When the build generates the migrations
    Then the migration of "account" creates the event table "account_event" partitioned by the time an event is recorded
    And it creates the state table "account_state" with column "balance" of type "numeric(12,2)" and a validity period
    And it creates the stream table "account_stream" that keeps one version per stream
    And it creates the idempotency table "account_idempotency"
    And it creates the outbox "account_outbox"

  @id:scn~composition.aggregate-table-generator-maps-every-domain-type-to-a-column-type~1
  # Covers: req~generate-the-tables-of-an-aggregate~1
  # Covers: uc~composition.aggregate-table-generator~1
  # Needs: at
  Scenario Outline: Map every domain type to a column type of the plugin
    Given the domain schema of aggregate "account" with field "value" of type "<domain type>"
    And the database plugin "postgresql" is chosen
    When the build generates the migrations
    Then the state table "account_state" has column "value" of type "<column type>"

    Examples:
      | domain type   | column type   |
      | TEXT          | text          |
      | INTEGER       | bigint        |
      | DECIMAL(12,2) | numeric(12,2) |
      | BOOLEAN       | boolean       |
      | TIMESTAMP     | timestamptz   |
      | UUID          | uuid          |
      | JSON          | jsonb         |

  @id:scn~composition.aggregate-table-generator-refuses-a-build-without-a-database-plugin~1
  # Covers: req~generate-the-tables-of-an-aggregate~1
  # Covers: uc~composition.aggregate-table-generator~1
  # Needs: at
  Scenario: Refuse a build without a database plugin
    Given no database plugin is chosen
    When the build generates the migrations
    Then the build fails with error code "E-COMP-7" that lists the available database plugins
    And no migration is written

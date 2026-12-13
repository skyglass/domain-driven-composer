@pending
Feature: migration-script-storer
  Store the migration scripts before their barrier.

  @id:scn~transaction-log.migration-script-storer-stores-the-scripts-before-a-barrier~1
  # Covers: req~durable-ordered-transaction-log~2
  # Covers: uc~transaction-log.migration-script-storer~1
  Scenario: Store the migration scripts before their barrier
    Given a validated upload with scripts "V1__orders.sql" and "V2__items.sql" for schema "SALES"
    When the scripts are stored in the log
    Then the log holds the scripts followed by a barrier

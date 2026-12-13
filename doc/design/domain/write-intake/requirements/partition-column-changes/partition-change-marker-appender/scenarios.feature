@pending
Feature: partition-change-marker-appender
  A migration changes the structure that routing depends on; the transaction log decides the routing of every affected table
  at the position of the migration's markers, in one log transaction with them.

  Background:
    Given schema "SALES" has the owner "orders-service" with the release of Flyway version 7
    And table "SALES.ORDERS" has the primary key "SALES.ORDERS.ID" and the column "SALES.ORDERS.CUSTOMER_ID"

  @id:scn~transaction-log.partition-change-marker-appender-rederives-a-default-whose-column-was-dropped~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-change-marker-appender~1
  Scenario: Derive the default again when a migration drops its column
    Given "SALES.ORDERS" is routed by its derived default "SALES.ORDERS.CUSTOMER_ID"
    When Flyway version 8 drops column "SALES.ORDERS.CUSTOMER_ID" and its markers are appended
    Then from the markers' position "SALES.ORDERS" is routed by "SALES.ORDERS.ID" with the reason "REDERIVED_AFTER_SCHEMA_CHANGE"

  @id:scn~transaction-log.partition-change-marker-appender-routes-a-table-globally-when-its-declared-column-is-retyped~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-change-marker-appender~1
  Scenario: Route a table globally when a migration retypes its declared column
    Given the partition declaration routes "SALES.ORDERS" by "SALES.ORDERS.CUSTOMER_ID"
    When Flyway version 8 changes the type of "SALES.ORDERS.CUSTOMER_ID" and its markers are appended
    Then from the markers' position "SALES.ORDERS" is "NOT_PARTITIONABLE" with the reason "INVALID_DECLARATION"
    And the schema owner is flagged with the table and the column

  @id:scn~transaction-log.partition-change-marker-appender-keeps-routing-when-a-derived-column-is-renamed~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-change-marker-appender~1
  Scenario: Keep the routing when a migration renames the column of a derived default
    Given "SALES.ORDERS" is routed by its derived default "SALES.ORDERS.CUSTOMER_ID"
    When Flyway version 8 renames "SALES.ORDERS.CUSTOMER_ID" to "SALES.ORDERS.CUST_ID" and its markers record the rename
    Then "SALES.ORDERS" is routed by "SALES.ORDERS.CUST_ID" with the same routing version
    And no barrier runs for "SALES.ORDERS"

  @id:scn~transaction-log.partition-change-marker-appender-keeps-routing-when-a-declared-column-is-renamed~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-change-marker-appender~1
  Scenario: Keep the routing when a migration renames a declared column that the declaration still names
    Given the partition declaration routes "SALES.ORDERS" by "SALES.ORDERS.CUSTOMER_ID"
    When Flyway version 8 renames "SALES.ORDERS.CUSTOMER_ID" to "SALES.ORDERS.CUST_ID" with the unchanged declaration
    Then "SALES.ORDERS" is routed by "SALES.ORDERS.CUST_ID" with the same routing version
    And the warning "DECLARED_COLUMN_RENAMED" names the old and the new column

  @id:scn~transaction-log.partition-change-marker-appender-refuses-a-later-upload-naming-a-renamed-column~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-change-marker-appender~1
  Scenario: Refuse a later upload whose declaration names a renamed column
    Given Flyway version 8 renamed "SALES.ORDERS.CUSTOMER_ID" to "SALES.ORDERS.CUST_ID"
    When "orders-service" uploads Flyway version 9 with a declaration that still routes "SALES.ORDERS" by the old column
    Then the upload is refused with the reason "INVALID_PARTITION_DECLARATION" and a JSON Pointer to the column

  @id:scn~transaction-log.partition-change-marker-appender-keeps-a-default-after-an-unrelated-key-change~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-change-marker-appender~1
  Scenario: Keep a derived default after an unrelated key change, and flag the schema owner
    Given "SALES.ORDERS" is routed by its derived default "SALES.ORDERS.ID"
    When Flyway version 8 changes the primary key to ("SALES.ORDERS.CUSTOMER_ID", "SALES.ORDERS.ID"), whose first column would be chosen
    Then "SALES.ORDERS" stays routed by "SALES.ORDERS.ID" with the same routing version
    And the schema owner is flagged that the derived default differs from the current keys

  @id:scn~transaction-log.partition-change-marker-appender-routes-globally-when-the-key-leaves-the-partition~2
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-change-marker-appender~1
  Scenario: Route a table globally when its primary key no longer contains its derived partition column
    Given "SALES.ORDERS" is routed by its derived default "SALES.ORDERS.ID"
    When Flyway version 8 changes the primary key to "SALES.ORDERS.ORDER_NO", which no longer contains "SALES.ORDERS.ID"
    Then from the markers' position "SALES.ORDERS" is "NOT_PARTITIONABLE" with the reason "KEY_OUTSIDE_PARTITION"

  @id:scn~transaction-log.partition-change-marker-appender-keeps-a-declared-partition-when-the-key-changes~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-change-marker-appender~1
  Scenario: Keep the routing of a declared partition column when the primary key no longer contains it
    Given the schema release declares the partition column "SALES.ORDERS.CUSTOMER_ID" for "SALES.ORDERS"
    When Flyway version 8 changes the primary key so that it no longer contains "SALES.ORDERS.CUSTOMER_ID"
    Then "SALES.ORDERS" stays routed by "SALES.ORDERS.CUSTOMER_ID" with the same routing version

  @id:scn~transaction-log.partition-change-marker-appender-routes-globally-for-a-foreign-key-without-mapping~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-change-marker-appender~1
  Scenario: Route a table globally for a new foreign key without a co-partition mapping
    Given "SALES.ORDER_ITEMS" is routed by "SALES.ORDER_ITEMS.ID"
    When Flyway version 8 adds a foreign key from "SALES.ORDER_ITEMS" to "SALES.ORDERS" and the declaration has no mapping for it
    Then from the markers' position "SALES.ORDER_ITEMS" is "NOT_PARTITIONABLE" with the reason "FOREIGN_KEY_WITHOUT_MAPPING"

  @id:scn~transaction-log.partition-change-marker-appender-makes-a-table-partitionable-when-the-foreign-key-is-removed~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-change-marker-appender~1
  Scenario: Make a table partitionable again when its unmapped foreign key is removed
    Given "SALES.ORDER_ITEMS" is not partitionable because of an unmapped foreign key
    When Flyway version 9 drops that foreign key and its markers are appended
    Then after the barrier "SALES.ORDER_ITEMS" is routed by its derived default

  @id:scn~transaction-log.partition-change-marker-appender-removes-the-routing-of-a-dropped-table~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-change-marker-appender~1
  Scenario: Remove the routing of a dropped table, and warn about its declaration entry
    Given the partition declaration routes "SALES.ORDERS" by "SALES.ORDERS.CUSTOMER_ID"
    When Flyway version 8 drops table "SALES.ORDERS" with the unchanged declaration
    Then the routing of "SALES.ORDERS" is removed at the markers' position with the reason "TABLE_DROPPED"
    And the warning "DECLARED_TABLE_MISSING" names "SALES.ORDERS"

  @id:scn~transaction-log.partition-change-marker-appender-applies-the-declaration-to-a-recreated-table~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-change-marker-appender~1
  Scenario: Apply the declaration to a table dropped and created again
    Given the partition declaration routes "SALES.ORDERS" by "SALES.ORDERS.CUSTOMER_ID"
    When Flyway version 8 drops table "SALES.ORDERS" and creates it again with the same columns
    Then "SALES.ORDERS" has a new table identity with no state of the old one
    And after the barrier "SALES.ORDERS" is routed by "SALES.ORDERS.CUSTOMER_ID" with source "SCHEMA_RELEASE"

  @id:scn~transaction-log.partition-change-marker-appender-keeps-routing-when-a-table-is-renamed~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-change-marker-appender~1
  Scenario: Keep the routing of a table that a migration renames
    Given the partition declaration routes "SALES.ORDERS" by "SALES.ORDERS.CUSTOMER_ID"
    When Flyway version 8 renames table "SALES.ORDERS" to "SALES.CUSTOMER_ORDERS" with the unchanged declaration
    Then "SALES.CUSTOMER_ORDERS" is routed by "SALES.CUSTOMER_ORDERS.CUSTOMER_ID" with the same routing version
    And the warning "DECLARED_TABLE_MISSING" names "SALES.ORDERS"

  @id:scn~transaction-log.partition-change-marker-appender-commits-markers-and-routing-together~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-change-marker-appender~1
  Scenario Outline: Commit the markers and the partition change as one log transaction
    Given Flyway version 8 ran on the reference with a declaration that routes "SALES.ORDERS" by "SALES.ORDERS.ID"
    When the leader fails <moment> the log transaction of the markers and the partition change commits
    Then after the new leader recovers, schema "SALES" is at Flyway version <version>
    And "SALES.ORDERS" is routed by <routing>

    Examples:
      | moment       | version | routing                                      |
      | just before  | 7       | its routing before the migration             |
      | just after   | 8       | "SALES.ORDERS.ID" with source "SCHEMA_RELEASE" |

@pending
Feature: partition-column-declarer
  A schema owner declares the partition columns of its tables in journal-partitioning.json, next to the schema's
  Flyway scripts, and the routing changes with the release at one switch position.

  Background:
    Given schema "SALES" has the owner "orders-service" with the release of Flyway version 7
    And table "SALES.ORDERS" has the primary key "ID" and the column "CUSTOMER_ID"

  @id:scn~transaction-log.partition-column-declarer-routes-a-table-by-its-declared-columns-from-the-release~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Route a table by its declared columns from the release
    Given "SALES.ORDERS" is routed by its derived default "ID"
    When "orders-service" uploads Flyway version 8 with a partition declaration of revision 1 that routes "ORDERS" by "CUSTOMER_ID"
    Then the partition change of "SALES.ORDERS" commits at the position of the migration markers of version 8
    And from that position "SALES.ORDERS" is routed by "CUSTOMER_ID" with source "SCHEMA_RELEASE"

  @id:scn~transaction-log.partition-column-declarer-replaces-the-declared-columns-of-a-table~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Replace the declared columns of a table
    Given "SALES.ORDERS" is routed by "CUSTOMER_ID" from a partition declaration of revision 1
    When "orders-service" uploads a partition declaration of revision 2 that routes "ORDERS" by "ID"
    Then a write accepted during the barrier goes to the global log
    And after the switch position "SALES.ORDERS" is routed by "ID" with source "SCHEMA_RELEASE"

  @id:scn~transaction-log.partition-column-declarer-falls-back-to-the-derived-default-without-a-declaration~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Fall back to the derived default when a table's declaration is removed
    Given "SALES.ORDERS" is routed by "CUSTOMER_ID" from a partition declaration of revision 1
    When "orders-service" uploads a partition declaration of revision 2 that does not name "ORDERS"
    Then after the switch position "SALES.ORDERS" is routed by "ID" with source "DERIVED_DEFAULT"

  @id:scn~transaction-log.partition-column-declarer-routes-a-table-declared-not-partitionable-globally~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Route a table declared not partitionable through the global log
    When "orders-service" uploads a partition declaration of revision 1 that declares "ORDERS" not partitionable with the reason "read globally"
    Then from the switch position every write to "SALES.ORDERS" goes to the global log
    And "SALES.ORDERS" is "NOT_PARTITIONABLE" with the reason "DECLARED_NOT_PARTITIONABLE"

  @id:scn~transaction-log.partition-column-declarer-makes-a-table-partitionable-again~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Make a table partitionable again
    Given "SALES.ORDERS" is declared not partitionable by a partition declaration of revision 1
    When "orders-service" uploads a partition declaration of revision 2 that routes "ORDERS" by "CUSTOMER_ID"
    Then after the barrier "SALES.ORDERS" is routed by "CUSTOMER_ID" with source "SCHEMA_RELEASE"

  @id:scn~transaction-log.partition-column-declarer-refuses-an-upload-with-an-invalid-declaration~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Refuse an upload whose partition declaration breaks its JSON Schema
    When "orders-service" uploads Flyway version 8 with a partition declaration that names table "BILLING.INVOICES"
    Then the upload is refused with the reason "INVALID_PARTITION_DECLARATION" and the JSON Pointer "/tables/BILLING.INVOICES"
    And no script runs and the routing of schema "SALES" does not change

  @id:scn~transaction-log.partition-column-declarer-routes-globally-when-the-migrated-structure-breaks-the-declaration~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Route a table globally when the migrated structure breaks its declaration
    When "orders-service" uploads Flyway version 8, which drops column "CUSTOMER_ID", with a partition declaration that routes "ORDERS" by "CUSTOMER_ID"
    Then the migration to version 8 succeeds
    And "SALES.ORDERS" is "NOT_PARTITIONABLE" with the reason "INVALID_DECLARATION"
    And an alert names "SALES.ORDERS" and the missing column "CUSTOMER_ID"

  @id:scn~transaction-log.partition-column-declarer-refuses-an-older-revision~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Refuse a partition declaration with an older revision
    Given the partition declaration of schema "SALES" has revision 3
    When an old instance of "orders-service" uploads a partition declaration of revision 2
    Then the upload is refused with the reason "PARTITIONING_REVISION_OUTDATED"
    And the routing of schema "SALES" does not change

  @id:scn~transaction-log.partition-column-declarer-refuses-the-same-revision-with-other-content~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Refuse the same revision with other content
    Given the partition declaration of schema "SALES" has revision 3
    When "orders-service" uploads another partition declaration of revision 3
    Then the upload is refused with the reason "PARTITIONING_REVISION_CONFLICT"

  @id:scn~transaction-log.partition-column-declarer-asks-to-retry-during-an-unfinished-partition-change~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Ask to retry an upload during an unfinished partition change
    Given the partition change of revision 3 for schema "SALES" is collecting its watermark vector
    When "orders-service" uploads a partition declaration of revision 4
    Then the upload is answered with 503 and the reason "PARTITION_CHANGE_IN_PROGRESS" and a Retry-After header

  @id:scn~transaction-log.partition-column-declarer-changes-nothing-for-an-identical-declaration~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Change nothing for an identical declaration
    Given the partition declaration of schema "SALES" has revision 3
    When "orders-service" uploads the same partition declaration of revision 3 again
    Then no partition change is committed

  @id:scn~transaction-log.partition-column-declarer-refuses-no-client-for-a-declaration-only-release~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Refuse no client for a release that changes only the declaration
    Given client "billing-service" uses the release of Flyway version 7 of schema "SALES"
    When "orders-service" uploads the unchanged Flyway version 7 with a partition declaration of revision 2
    Then schema "SALES" is not drained
    And a write of "billing-service" to "SALES.ORDERS" is accepted

  @id:scn~transaction-log.partition-column-declarer-reports-a-low-cardinality-table-with-counts-only~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Report a low-cardinality partition column with counts only
    Given the transaction log has 16 partition buckets
    And column "IS_ACTIVE" of "SALES.ORDERS" has 2 distinct values in the sample of the reference
    When a partition declaration that routes "ORDERS" by "IS_ACTIVE" is released
    Then the warning "LOW_CARDINALITY" for "SALES.ORDERS" names 2 distinct values and the threshold 160
    And the warning contains no sampled value

  @id:scn~transaction-log.partition-column-declarer-silences-an-acknowledged-warning~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Silence an acknowledged warning
    Given column "IS_ACTIVE" of "SALES.ORDERS" has 2 distinct values in the sample of the reference
    When a partition declaration that routes "ORDERS" by "IS_ACTIVE" and acknowledges "LOW_CARDINALITY" is released
    Then no warning "LOW_CARDINALITY" is raised for "SALES.ORDERS"

  @id:scn~transaction-log.partition-column-declarer-holds-both-tables-when-a-mapping-is-removed~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Hold both tables in the barrier when a co-partition mapping is removed
    Given "SALES.ORDER_ITEMS" is co-partitioned with "SALES.ORDERS" by a mapping of revision 3
    And a bucket holds a multi-table transaction on both tables that is not consolidated
    When "orders-service" uploads a partition declaration of revision 4 without that mapping
    Then new writes to "SALES.ORDERS" and "SALES.ORDER_ITEMS" go to the global log until the switch position
    And the pending multi-table transaction applies before any write accepted after the switch

  @id:scn~transaction-log.partition-column-declarer-finishes-the-barrier-after-a-leader-failure~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Finish the barrier of a declaration-only release after a leader failure
    Given a partition declaration of revision 2 changes the routing of "SALES.ORDERS" without new scripts
    And its barrier is collecting the watermark vector
    When the leader fails
    Then the new leader finishes the same partition change from the committed metadata
    And exactly one switch position is committed for revision 2, and no transaction is lost or reordered

  @id:scn~transaction-log.partition-column-declarer-answers-the-routing-changes-of-a-release~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Answer the routing changes a release would make
    Given "SALES.ORDERS" is routed by its derived default "SALES.ORDERS.ID"
    When "orders-service" uploads, with validateOnly, a partition declaration that routes "ORDERS" by "CUSTOMER_ID"
    Then the answer lists "SALES.ORDERS" with its old routing by "SALES.ORDERS.ID" and its new routing by "SALES.ORDERS.CUSTOMER_ID"
    And nothing is stored

  @id:scn~transaction-log.partition-column-declarer-splits-a-range~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Split a range, and route its new part by the bucket of its lower bound
    Given "SALES.EVENTS" is declared with ranges from "2026-01-01" by "SALES.EVENTS.CREATED_AT" in revision 3
    And a bucket holds an acknowledged write for "2026-08-15" that is not consolidated
    When "orders-service" uploads revision 4, which adds a range from "2026-07-01"
    Then new writes to "SALES.EVENTS" go to the global log until the switch position
    And the write for "2026-08-15" applies before any write accepted after the switch
    And after the switch a write for "2026-08-15" goes to the bucket the bucket function gives for "2026-07-01"

  @id:scn~transaction-log.partition-column-declarer-merges-two-ranges~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Merge two ranges
    Given "SALES.EVENTS" is declared with ranges from "2026-01-01" and "2026-07-01" in revision 4
    When "orders-service" uploads revision 5 without the range from "2026-07-01"
    Then after the barrier a write for "2026-08-15" goes to the bucket the bucket function gives for "2026-01-01"
    And the routing version of "SALES.EVENTS" is raised once

  @id:scn~transaction-log.partition-column-declarer-switches-a-table-between-hash-and-range~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Switch a table from hash to range routing, and report a hot range
    Given "SALES.EVENTS" is declared with hash routing by "SALES.EVENTS.ID" in revision 1
    When "orders-service" uploads revision 2 with range routing by the always-increasing "SALES.EVENTS.CREATED_AT"
    Then the upload reports the warning "HOT_RANGE" for "SALES.EVENTS"
    And the whole table goes through the barrier, and after the switch every write is routed by its range

  @id:scn~transaction-log.partition-column-declarer-refuses-a-range-declaration-with-two-columns~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Refuse a range declaration with two columns or unordered bounds
    When "orders-service" uploads a declaration with range routing of "SALES.EVENTS" by two columns
    Then the upload is refused with the reason "INVALID_PARTITION_DECLARATION" and a JSON Pointer to the columns
    When "orders-service" uploads a declaration with ranges from "2026-07-01" and then "2026-01-01"
    Then the upload is refused with the reason "INVALID_PARTITION_DECLARATION" and a JSON Pointer to the second range

  @id:scn~transaction-log.partition-column-declarer-fits-deployments-with-different-bucket-counts~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~transaction-log.partition-column-declarer~1
  Scenario: Use one range declaration in deployments with different bucket counts
    Given deployment "dev" has 4 partition buckets and deployment "prod" has 16
    When both receive the same declaration with ranges from "2026-01-01" and "2026-07-01"
    Then both route "SALES.EVENTS" by the same two ranges
    And each deployment gives each range the bucket its bucket function gives for the range's lower bound

@pending
Feature: partition-change-write-router
  A producer receives one acknowledgement for a submission while the gateway
  changes a table's partition routing at a durable global-log position.

  Background:
    Given the transaction log has partition buckets
    And producer "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER

  @id:scn~write-intake.partition-change-write-router-switches-partition-routing-at-one-global-position~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~write-intake.partition-change-write-router~1
  Scenario: Switch routing at one durable global position
    Given every instance routes SALES.ORDERS with routing version 4
    And a partitioned write to SALES.ORDERS was acknowledged before the change
    When the transaction log commits the partition change for SALES.ORDERS from routing version 4 to routing version 5 at global position 84
    Then every instance routes SALES.ORDERS with routing version 4 before global position 84
    And every instance routes SALES.ORDERS with routing version 5 from global position 84
    And the earlier partitioned write is applied before a write accepted with routing version 5

  @id:scn~write-intake.partition-change-write-router-routes-an-affected-write-globally-during-a-partition-change-barrier~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~write-intake.partition-change-write-router~1
  Scenario: Route an affected write globally during the barrier
    Given a partition change for SALES.ORDERS is collecting its watermark vector
    And a bucket holds an acknowledged SALES.ORDERS write that is not consolidated
    When the producer submits "UPDATE SALES.ORDERS SET STATUS = 'paid' WHERE ID = 7"
    Then the submission is acknowledged in the global log
    And the bucket write is consolidated before the partition change switch position
    And the global write applies after the bucket write

  @id:scn~write-intake.partition-change-write-router-returns-the-original-acknowledgement-across-a-routing-change~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~write-intake.partition-change-write-router~1
  Scenario: Return the original acknowledgement across a routing change
    Given the producer submitted "INSERT INTO SALES.ORDERS VALUES (7, 'new')" with correlation ID "order-7", acknowledged in the bucket of ID 7 with sequence 18
    And SALES.ORDERS now routes with a newer routing version to another destination
    When the producer submits "INSERT INTO SALES.ORDERS VALUES (7, 'new')" with correlation ID "order-7" again
    Then the submission response contains the original transaction ID, bucket log, and sequence 18
    And no log receives another entry

  @id:scn~write-intake.partition-change-write-router-refreshes-stale-partition-routing-without-a-second-append~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~write-intake.partition-change-write-router~1
  Scenario: Refresh stale partition routing without a second append
    Given instance "api-1" routes SALES.ORDERS with routing version 4
    And the bucket leader has routing version 5 for SALES.ORDERS
    When the producer submits "INSERT INTO SALES.ORDERS VALUES (8, 'new')" through instance "api-1"
    Then the stale routing is rejected internally
    And instance "api-1" refreshes routing version 5 and retries once
    And the submission response contains one acknowledgement
    And the transaction is appended once

  @id:scn~write-intake.partition-change-write-router-ignores-a-concurrent-retry-across-a-routing-change~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~write-intake.partition-change-write-router~1
  Scenario: Ignore a concurrent retry across a routing change
    Given the producer submitted "INSERT INTO SALES.ORDERS VALUES (9, 'new')" with correlation ID "order-9", committed in the bucket of ID 9 but not yet applied
    And a partition change for SALES.ORDERS is collecting its watermark vector
    When the producer submits "INSERT INTO SALES.ORDERS VALUES (9, 'new')" with correlation ID "order-9" again
    And the retry is committed in the global log
    Then consolidation applies the bucket entry and treats the global entry as a no-op
    And both submission responses contain the original transaction ID, bucket log, and sequence
    And the row with ID 9 is inserted once

  @id:scn~write-intake.partition-change-write-router-rederives-a-default-changed-outside-the-service~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~write-intake.partition-change-write-router~1
  Scenario: Derive a default again after its column changed outside the service
    Given SALES.ORDERS is routed by its derived default SALES.ORDERS.CUSTOMER_ID
    And a database administrator dropped SALES.ORDERS.CUSTOMER_ID on the reference outside the service
    When the producer submits "UPDATE SALES.ORDERS SET STATUS = 'paid' WHERE ID = 7"
    Then the submission is acknowledged in the global log
    And from the switch position SALES.ORDERS is routed by SALES.ORDERS.ID with the reason REDERIVED_AFTER_SCHEMA_CHANGE

  @id:scn~write-intake.partition-change-write-router-routes-globally-when-a-declared-column-changed-outside-the-service~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~write-intake.partition-change-write-router~1
  Scenario: Route a table globally when its declared column changed outside the service
    Given the partition declaration routes SALES.ORDERS by SALES.ORDERS.CUSTOMER_ID
    And a database administrator changed the type of SALES.ORDERS.CUSTOMER_ID on the reference outside the service
    When the producer submits "UPDATE SALES.ORDERS SET STATUS = 'paid' WHERE ID = 7"
    Then the submission is acknowledged in the global log
    And SALES.ORDERS stays NOT_PARTITIONABLE with the reason INVALID_DECLARATION until a release fixes the declaration

  @id:scn~write-intake.partition-change-write-router-routes-without-waiting-for-a-paused-subscriber~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~write-intake.partition-change-write-router~1
  Scenario: Route without waiting for a paused subscriber
    Given subscription "dr" is paused behind the switch position of a partition change of SALES.ORDERS
    When the producer submits "INSERT INTO SALES.ORDERS VALUES (10, 'new')"
    Then the submission is routed by the new routing version and acknowledged
    And subscription "dr" applies the global log in order when it resumes

  @id:scn~write-intake.partition-change-write-router-routes-keys-by-half-open-ranges~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~write-intake.partition-change-write-router~1
  Scenario Outline: Route a key by the half-open range that contains it
    Given SALES.EVENTS is declared with range routing by SALES.EVENTS.CREATED_AT with ranges from 2026-01-01 and 2026-07-01
    When the producer submits a write to SALES.EVENTS with CREATED_AT <value>
    Then the submission is acknowledged in <destination>

    Examples:
      | value      | destination                                  |
      | 2025-12-31 | the bucket of the range from 2026-01-01      |
      | 2026-06-30 | the bucket of the range from 2026-01-01      |
      | 2026-07-01 | the bucket of the range from 2026-07-01      |
      | NULL       | the global log                               |

  @id:scn~write-intake.partition-change-write-router-routes-a-predicate-spanning-ranges-globally~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~write-intake.partition-change-write-router~1
  Scenario: Route a predicate that spans two ranges through the global log
    Given SALES.EVENTS is declared with range routing by SALES.EVENTS.CREATED_AT with ranges from 2026-01-01 and 2026-07-01
    When the producer submits "DELETE FROM SALES.EVENTS WHERE CREATED_AT BETWEEN DATE '2026-06-01' AND DATE '2026-08-01'"
    Then the whole statement is acknowledged in the global log

  @id:scn~write-intake.partition-change-write-router-refreshes-a-stale-range-map~1
  # Covers: req~partition-column-changes~1
  # Covers: uc~write-intake.partition-change-write-router~1
  Scenario: Refresh a stale range map without a second append
    Given instance "api-1" routes SALES.EVENTS with routing version 4, before a range from 2026-07-01 was added
    And the bucket leader has routing version 5 with that range
    When the producer submits a write to SALES.EVENTS with CREATED_AT 2026-08-15 through instance "api-1"
    Then the stale routing is rejected internally
    And instance "api-1" refreshes routing version 5 and routes the write by the range from 2026-07-01
    And the transaction is appended once

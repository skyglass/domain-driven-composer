@pending
Feature: partitioning-checker
  A producer submits one SQL write statement, or several statements as one
  transaction, with typed parameters. Transactions with fixed values are appended
  to the durable transaction log and acknowledged with the log they were
  appended to and their sequences in it; everything else is rejected.
  Nothing is executed in PostgreSQL while the request is answered, so the
  acknowledgement carries no row counts, result sets, or generated keys.

  Background:
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"
    And every submission carries a new correlation ID unless a scenario names one

  @id:scn~write-intake.partitioning-checker-routes-partition-move-to-global-log~1
  # Covers: req~safe-partitioning~2
  # Covers: uc~write-intake.partitioning-checker~1
  Scenario: Send a statement that moves a row to another partition to the global log
    Given the transaction log has partition buckets
    And the partition column of SALES.ORDERS is ID
    And producer "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    When the producer submits "UPDATE SALES.ORDERS SET ID = 6 WHERE ID = 5"
    Then the submission response status is 202
    And the submission response contains log "GLOBAL"

  @id:scn~write-intake.partitioning-checker-routes-declared-partition-outside-key-to-bucket~1
  # Covers: req~safe-partitioning~2
  # Covers: uc~write-intake.partitioning-checker~1
  Scenario: Route a statement by a declared partition column that lies outside the primary key
    Given the transaction log has partition buckets
    And the schema release declares the partition column ORDER_ID for SALES.ORDER_HISTORY
    And the primary key of SALES.ORDER_HISTORY is HISTORY_ID in the reference database
    And producer "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    When the producer submits "INSERT INTO SALES.ORDER_HISTORY (HISTORY_ID, ORDER_ID) VALUES (77, 5)"
    Then the submission response status is 202
    And the submission response contains the log of the bucket of ORDER_ID 5

  @id:scn~write-intake.partitioning-checker-routes-derived-partition-outside-key-to-global-log~1
  # Covers: req~safe-partitioning~2
  # Covers: uc~write-intake.partitioning-checker~1
  Scenario: Send a statement to the global log when a derived partition column lies outside the primary key
    Given the transaction log has partition buckets
    And SALES.ORDERS is routed by its derived default CUSTOMER_ID and its primary key is now ORDER_NO in the reference database
    And producer "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    When the producer submits "INSERT INTO SALES.ORDERS (ORDER_NO, CUSTOMER_ID) VALUES (77, 2)"
    Then the submission response status is 202
    And the submission response contains log "GLOBAL"
    And table SALES.ORDERS is "NOT_PARTITIONABLE" with reason "KEY_OUTSIDE_PARTITION"

  @id:scn~write-intake.partitioning-checker-routes-child-without-mapping-to-global-log~1
  # Covers: req~safe-partitioning~2
  # Covers: uc~write-intake.partitioning-checker~1
  Scenario: Send a statement on a child table without a co-partition mapping to the global log
    Given the transaction log has partition buckets
    And SALES.ORDER_ITEMS has a foreign key ORDER_ID to SALES.ORDERS and no co-partition mapping
    And producer "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    When the producer submits "INSERT INTO SALES.ORDER_ITEMS (ID, ORDER_ID) VALUES (900, 5)"
    Then the submission response status is 202
    And the submission response contains log "GLOBAL"
    And table SALES.ORDER_ITEMS is "NOT_PARTITIONABLE" with reason "FOREIGN_KEY_WITHOUT_MAPPING"

  @id:scn~write-intake.partitioning-checker-routes-computed-partition-value-to-global-log~1
  # Covers: req~safe-partitioning~2
  # Covers: uc~write-intake.partitioning-checker~1
  Scenario: Send a statement whose partition value is computed to the global log
    Given the transaction log has partition buckets
    And the partition column of SALES.ORDERS is ID
    And producer "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    When the producer submits "UPDATE SALES.ORDERS SET STATUS = 'closed' WHERE ID = (SELECT MAX(ID) FROM SALES.ORDERS)"
    Then the submission response status is 202
    And the submission response contains log "GLOBAL"

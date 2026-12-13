@pending
Feature: acknowledgement-order-keeper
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

  @id:scn~write-intake.acknowledgement-order-keeper-places-global-transaction-after-earlier-partitioned-write~1
  # Covers: req~global-transactions-keep-acknowledgement-order~2
  # Covers: uc~write-intake.acknowledgement-order-keeper~1
  Scenario: Place a global transaction after a partitioned write acknowledged before it
    Given the transaction log has partition buckets
    And producer "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    And instance "api-1" acknowledged "UPDATE SALES.ORDERS SET STATUS = 'closed' WHERE ID = 5" in the bucket of ID 5
    And that bucket has not been consolidated since
    When the producer submits "DELETE FROM SALES.ORDERS WHERE STATUS = 'closed'" through instance "api-2"
    Then the submission response status is 202
    And the submission response contains log "GLOBAL"
    And the global log holds the UPDATE before the DELETE
    And after apply, row 5 of SALES.ORDERS does not exist

  @id:scn~write-intake.acknowledgement-order-keeper-does-not-wait-for-unrelated-partitioned-writes~1
  # Covers: req~global-transactions-keep-acknowledgement-order~2
  # Covers: uc~write-intake.acknowledgement-order-keeper~1
  Scenario: Do not wait at apply for a partitioned write on tables a global transaction does not touch
    Given the transaction log has partition buckets
    And the apply queue of SALES.ORDERS holds transactions that are waiting
    When the producer submits a transaction that writes BILLING.INVOICES and BILLING.PAYMENTS through instance "api-2"
    Then the submission response status is 202
    And after the next consolidation run, the transaction applies all or nothing, while the queue of SALES.ORDERS is still waiting

  @id:scn~write-intake.acknowledgement-order-keeper-waits-for-the-queues-of-its-own-tables~1
  # Covers: req~global-transactions-keep-acknowledgement-order~2
  # Covers: uc~write-intake.acknowledgement-order-keeper~1
  Scenario: Apply a multi-table transaction after earlier transactions in the queues of its tables
    Given the transaction log has partition buckets
    And the apply queue of SALES.ORDERS holds an earlier transaction that has not been applied
    When the producer submits a transaction that writes SALES.ORDERS and SALES.ITEMS
    Then the earlier transaction is applied first
    And the multi-table transaction has a commit of its own

  @id:scn~write-intake.acknowledgement-order-keeper-delays-a-global-transaction-while-a-bucket-is-down~1
  # Covers: req~global-transactions-keep-acknowledgement-order~2
  # Covers: uc~write-intake.acknowledgement-order-keeper~1
  Scenario: Delay a global transaction, and do not refuse it, while a bucket leader does not answer
    Given the transaction log has partition buckets
    And the leader of one partition bucket does not answer
    When the producer submits "DELETE FROM SALES.ORDERS WHERE STATUS = 'closed'" with correlation ID "c-1"
    Then the submission response status is 202
    And an alert names the bucket
    When the bucket leader answers again
    Then the next consolidation run places the DELETE after that bucket's committed writes

  @id:scn~write-intake.acknowledgement-order-keeper-places-journal-entry-after-earlier-partitioned-write~1
  # Covers: req~global-transactions-keep-acknowledgement-order~2
  # Covers: uc~write-intake.acknowledgement-order-keeper~1
  Scenario: Place an entry the transaction log writes itself after earlier partitioned writes
    Given the transaction log has partition buckets
    And instance "api-1" acknowledged "INSERT INTO SALES.ORDERS (ID, NOTE) VALUES (7, 'x')" in the bucket of ID 7
    And that bucket has not been consolidated since
    When the transaction log appends a schema change entry for SALES.ORDERS
    Then the global log holds the INSERT before the schema change entry

  @id:scn~write-intake.acknowledgement-order-keeper-answers-retryable-when-watermark-unavailable~1
  # Covers: req~global-transactions-keep-acknowledgement-order~2
  # Covers: uc~write-intake.acknowledgement-order-keeper~1
  Scenario: Answer a retryable error when a bucket leader does not report its watermark for an entry the transaction log writes
    Given the transaction log has partition buckets
    And the leader of one partition bucket does not answer
    When an owner's migration needs a schema change entry for SALES.ORDERS
    Then the answer is 503 with a Retry-After header
    And the global log is unchanged
    When the bucket leader answers again and the owner repeats the request
    Then the global log holds the schema change entry once

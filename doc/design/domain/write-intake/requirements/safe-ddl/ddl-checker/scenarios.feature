@pending
Feature: ddl-checker
  A client submits SQL through its driver over PostgreSQL's protocol. DDL on a exclusive replicable virtual schema changes only
  through the schema owner's migrations, so the write path refuses it, whole transactions included, and runs nothing.

  Background:
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"

  @id:scn~write-intake.ddl-checker-rejects-ddl~2
  # Covers: req~safe-ddl~5
  # Covers: uc~write-intake.ddl-checker~1
  Scenario: Reject DDL sent through the gateway
    Given client "orders-service" is authenticated with role SGC_GATEWAY_PRODUCER
    When the client sends the DDL "ALTER TABLE SALES.ORDERS ADD NOTE VARCHAR(100)"
    Then the submission is refused with reason "DDL_NOT_ACCEPTED"
    And the DDL was not run on the reference
    And the transaction log head is still at position 41

  @id:scn~write-intake.ddl-checker-rejects-a-transaction-holding-ddl~2
  # Covers: req~safe-ddl~5
  # Covers: uc~write-intake.ddl-checker~1
  Scenario: Reject a whole transaction that holds DDL
    Given client "orders-service" is authenticated with role SGC_GATEWAY_PRODUCER
    When the client submits a transaction of "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (1, 'new')" and the DDL "DROP TABLE SALES.ORDERS"
    Then the submission is refused with reason "DDL_NOT_ACCEPTED"
    And the transaction log head is still at position 41

  @pending
  # Runs with check-each-statement-of-a-driver-transaction-as-it-is-sent, which tracks schema releases (maintainer, 2026-12-09).
  @id:scn~write-intake.ddl-checker-accepts-a-client-on-an-older-schema-release~1
  # Covers: req~safe-ddl~5
  # Covers: uc~write-intake.ddl-checker~1
  Scenario: Accept a client that still uses an older release of the schema
    Given producer "reports-script" is authenticated with role SGC_GATEWAY_PRODUCER
    And the latest release of schema SALES is newer than the one the producer uses
    When the producer submits "INSERT INTO SALES.ORDERS (ID) VALUES (1)"
    Then the submission is acknowledged
    And the producer's release is recorded as not the latest

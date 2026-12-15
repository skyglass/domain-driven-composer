@pending
Feature: hidden-non-determinism-detector
  A client writes through its driver over PostgreSQL's protocol. A value the statement does not show, such as a
  view's function, an identity column, or a column's default, is fixed once at intake too, or the write is refused.

  Background:
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"
    And client "orders-service" is authenticated with role SGC_GATEWAY_PRODUCER

  @id:scn~write-intake.hidden-non-determinism-detector-rejects-a-view-with-a-value-that-differs-per-database~2
  # Covers: req~detect-hidden-non-determinism~1
  # Covers: uc~write-intake.hidden-non-determinism-detector~1
  Scenario: Refuse a write that reads a view with a value that differs per database
    Given the view SALES.V selects RANDOM()
    When the client inserts "INSERT INTO SALES.S SELECT * FROM SALES.V"
    Then the submission is refused with reason "NON_DETERMINISTIC_VALUES"
    And the refusal's detail is "VIEW_VALUE"

  @id:scn~write-intake.hidden-non-determinism-detector-allocates-a-value-for-an-identity-column~2
  # Covers: req~detect-hidden-non-determinism~1
  # Covers: uc~write-intake.hidden-non-determinism-detector~1
  Scenario: Allocate the value of an identity column in the global log
    Given the column SALES.EVENTS.ID is an identity column
    When the client inserts "INSERT INTO SALES.EVENTS (PAYLOAD) VALUES ('a')"
    Then the transaction is acknowledged
    And the transaction is logged with an allocated value for SALES.EVENTS.ID
    And the acknowledgement returns that value for SALES.EVENTS.ID

  @id:scn~write-intake.hidden-non-determinism-detector-rejects-an-insert-select-leaving-an-identity-column-to-postgresql~2
  # Covers: req~detect-hidden-non-determinism~1
  # Covers: uc~write-intake.hidden-non-determinism-detector~1
  Scenario: Refuse an insert from a query that leaves an identity column to PostgreSQL
    Given the column SALES.EVENTS.ID is an identity column
    When the client inserts "INSERT INTO SALES.EVENTS (PAYLOAD) SELECT NOTE FROM SALES.NOTES"
    Then the submission is refused with reason "NON_DETERMINISTIC_KEY"
    And the refusal's detail is "IDENTITY_COLUMN"

  @id:scn~write-intake.hidden-non-determinism-detector-asks-to-retry-while-table-metadata-is-not-known~2
  # Covers: req~detect-hidden-non-determinism~1
  # Covers: uc~write-intake.hidden-non-determinism-detector~1
  Scenario: Ask to retry a write that may omit a column while the table's metadata is not known
    Given the metadata of table SALES.NEW_TABLE is not known
    When the client inserts "INSERT INTO SALES.NEW_TABLE (ID) VALUES (1)"
    Then the submission is refused with reason "TABLE_METADATA_NOT_KNOWN", retryable

  @id:scn~write-intake.hidden-non-determinism-detector-accepts-a-retry-once-table-metadata-is-known~2
  # Covers: req~detect-hidden-non-determinism~1
  # Covers: uc~write-intake.hidden-non-determinism-detector~1
  Scenario: Accept a retried write once the table's metadata is known
    Given the metadata of table SALES.NEW_TABLE is not known
    And the client's "INSERT INTO SALES.NEW_TABLE (ID) VALUES (1)" was refused as retryable
    When the metadata of table SALES.NEW_TABLE becomes known
    And the client inserts "INSERT INTO SALES.NEW_TABLE (ID) VALUES (1)" again
    Then the transaction is acknowledged

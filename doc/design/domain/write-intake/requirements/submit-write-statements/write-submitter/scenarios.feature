@pending
Feature: write-submitter
  A client submits one SQL write statement, or several statements as one transaction, with their parameters, through
  its driver over PostgreSQL's protocol. The one write path of every channel appends a transaction with fixed
  values durably to the transaction log and acknowledges it with the log it was appended to and its sequence in it; everything
  else is refused. Nothing runs in PostgreSQL on the path of the request: PostgreSQL runs the transaction when the transaction log is
  applied.

  Background:
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"

  @id:scn~write-intake.write-submitter-appends-insert-to-log~3
  # Covers: req~submit-write-statements~5
  # Covers: uc~write-intake.write-submitter~1
  Scenario: Append a parameterized INSERT to the log
    Given client "orders-service" is authenticated with role SGC_GATEWAY_PRODUCER
    When the client submits "INSERT INTO SALES.ORDERS VALUES (?, ?)" with parameters DECIMAL 1 and VARCHAR "open"
    Then the transaction is acknowledged with a transaction ID, log "GLOBAL", and sequence 42
    And log position 42 holds that statement with its typed parameters, schema "SALES", and client "orders-service"
    And log position 42 is marked "BATCHABLE"
    And no statement was sent to PostgreSQL

  @id:scn~write-intake.write-submitter-appends-update-with-current-values~3
  # Covers: req~submit-write-statements~5
  # Covers: uc~write-intake.write-submitter~1
  Scenario: Append an UPDATE that uses current column values
    Given client "orders-service" is authenticated with role SGC_GATEWAY_PRODUCER
    When the client submits "UPDATE SALES.ORDERS SET STATUS = STATUS || ? WHERE ID = ?" with parameters VARCHAR "-late" and DECIMAL 1
    Then the transaction is acknowledged with log "GLOBAL" and sequence 42
    And log position 42 is marked "ORDERED"
    And no statement was sent to PostgreSQL

  @id:scn~write-intake.write-submitter-appends-transaction-atomically~4
  # Covers: req~submit-write-statements~5
  # Covers: uc~write-intake.write-submitter~1
  Scenario: Append a multi-statement transaction as one log transaction
    Given client "orders-service" is authenticated with role SGC_GATEWAY_PRODUCER
    When the client submits a transaction of "INSERT INTO SALES.ORDERS VALUES (2, 'open')" and "DELETE FROM SALES.ORDERS WHERE ID = 1"
    Then the transaction is acknowledged with log "GLOBAL", sequence 42, and statement count 2 under one transaction ID
    And log position 42 holds both statements as one log entry, with statement indexes 1 and 2

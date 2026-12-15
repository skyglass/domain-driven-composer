@pending
Feature: non-deterministic-statement-acceptor
  A client writes through its driver over PostgreSQL's protocol. A value that would differ per database is fixed
  once at intake and logged, so every database applies the same value; a write whose values cannot be fixed is
  refused with its reason and detail, and nothing is appended or run.

  Background:
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"
    And client "orders-service" is authenticated with role SGC_GATEWAY_PRODUCER
    And the tables SALES.ORDERS, SALES.SESSIONS, and SALES.TOTALS of the examples exist

  @id:scn~write-intake.non-deterministic-statement-acceptor-pins-per-statement-constant~2
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario: Pin a per-statement constant to the acceptance time of the log
    Given the session time zone of the submission is "UTC"
    When the client writes "UPDATE SALES.ORDERS SET CLOSED_AT = CURRENT_TIMESTAMP WHERE ID = 1"
    Then the transaction is acknowledged
    And log position 42 holds "UPDATE SALES.ORDERS SET CLOSED_AT = ? WHERE ID = 1" with the entry's acceptance time as its parameter
    And applying position 42 binds the entry's acceptance time in UTC as TIMESTAMP(3)
    And the acknowledgement names CURRENT_TIMESTAMP as fixed by the gateway

  @id:scn~write-intake.non-deterministic-statement-acceptor-pins-the-clients-postgresql-user~1
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario Outline: Pin CURRENT_USER and USER to the client's PostgreSQL user
    When the client writes "UPDATE SALES.ORDERS SET OWNER = <function> WHERE ID = 1"
    Then the transaction is acknowledged
    And log position 42 holds "UPDATE SALES.ORDERS SET OWNER = ? WHERE ID = 1" with the client's PostgreSQL user as its parameter
    And the acknowledgement names <function> as fixed by the gateway

    Examples:
      | function     |
      | CURRENT_USER |
      | USER         |

  @id:scn~write-intake.non-deterministic-statement-acceptor-pins-an-omitted-column-whose-default-is-the-clients-user~1
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario: Pin an omitted column whose default is CURRENT_USER
    Given column SALES.ORDERS.CREATED_BY has the default CURRENT_USER
    When the client writes "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (3, 'open')"
    Then the transaction is acknowledged
    And log position 42 holds "INSERT INTO SALES.ORDERS (ID, STATUS, \"CREATED_BY\") VALUES (3, 'open', CAST(? AS VARCHAR(128)))" with the client's PostgreSQL user as its parameter

  @id:scn~write-intake.non-deterministic-statement-acceptor-generates-values-of-known-rows~2
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario: Generate per-row values when the rows are known
    When the client writes "INSERT INTO SALES.ORDERS (ID, TOKEN) VALUES (1, SYS_GUID())"
    Then the transaction is acknowledged
    And log position 42 holds "INSERT INTO SALES.ORDERS (ID, TOKEN) VALUES (1, ?)" with one generated parameter CHAR(48)
    And the acknowledgement names SYS_GUID as fixed by the gateway

  @id:scn~write-intake.non-deterministic-statement-acceptor-rejects-per-row-values-of-unknown-rows~2
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario: Refuse per-row values of a set-based statement
    When the client writes "UPDATE SALES.ORDERS SET SECRET_NOTE = RANDOM() WHERE STATUS = 'open'"
    Then the submission is refused with reason "NON_DETERMINISTIC_VALUES"
    And the answer does not contain "SECRET_NOTE"
    And the transaction log head is still at position 41

  @id:scn~write-intake.non-deterministic-statement-acceptor-rejects-generated-key-without-source-key~2
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario: Refuse a generated key from a source without a unique key
    Given table SALES.STAGE has no unique key
    When the client writes "INSERT INTO SALES.ORDERS (ID) SELECT SYS_GUID() FROM SALES.STAGE"
    Then the submission is refused with reason "NON_DETERMINISTIC_KEY"
    And the transaction log head is still at position 41

  @id:scn~write-intake.non-deterministic-statement-acceptor-rejects-a-function-nobody-listed~2
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario: Refuse a write with a function nobody listed
    Given SALES.MY_SCORE is a function nobody listed
    When the client writes "UPDATE SALES.ORDERS SET SCORE = SALES.MY_SCORE(ID) WHERE STATUS = 'open'"
    Then the submission is refused with reason "NOT_PROVEN_DETERMINISTIC"
    And the refusal's detail is "UNLISTED_FUNCTION"
    And the transaction log head is still at position 41

  @id:scn~write-intake.non-deterministic-statement-acceptor-rejects-a-caller-function~2
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario: Refuse a write whose value depends on the session that runs it
    When the client writes "UPDATE SALES.ORDERS SET NOTE = CURRENT_SESSION WHERE ID = 1"
    Then the submission is refused with reason "NOT_PROVEN_DETERMINISTIC"
    And the refusal's detail is "CALLER_FUNCTION"
    And the transaction log head is still at position 41

  @id:scn~write-intake.non-deterministic-statement-acceptor-rejects-an-external-source~2
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario: Refuse a write that reads a system table
    When the client writes "INSERT INTO SALES.SESSIONS SELECT SESSION_ID FROM SYS.EXA_DBA_SESSIONS"
    Then the submission is refused with reason "NOT_PROVEN_DETERMINISTIC"
    And the refusal's detail is "EXTERNAL_SOURCE"
    And the transaction log head is still at position 41

  @id:scn~write-intake.non-deterministic-statement-acceptor-rejects-an-unregistered-script~2
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario: Refuse a script that is not registered
    When the client writes "EXECUTE SCRIPT SALES.REFRESH_ORDERS()"
    Then the submission is refused with reason "NOT_PROVEN_DETERMINISTIC"
    And the refusal's detail is "UNREGISTERED_SCRIPT"
    And the transaction log head is still at position 41

  @id:scn~write-intake.non-deterministic-statement-acceptor-rejects-unrecognized-statement~3
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario: Refuse a statement the classifier cannot recognize
    When the client writes "FROBNICATE SALES.ORDERS"
    Then the submission is refused with reason "NOT_PROVEN_DETERMINISTIC"
    And the refusal's detail is "NOT_UNDERSTOOD"
    And the transaction log head is still at position 41

  @id:scn~write-intake.non-deterministic-statement-acceptor-rejects-a-floating-point-sum~2
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario: Refuse a write that sums floating-point values
    Given the column SALES.MEASUREMENTS.VALUE is of type DOUBLE
    When the client writes "INSERT INTO SALES.TOTALS SELECT SUM(VALUE) FROM SALES.MEASUREMENTS"
    Then the submission is refused with reason "NOT_PROVEN_DETERMINISTIC"
    And the refusal's detail is "FLOATING_POINT_AGGREGATE"
    And the transaction log head is still at position 41

  @id:scn~write-intake.non-deterministic-statement-acceptor-waits-for-time-zone-rules~2
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario: Ask to retry while the time zone rules are not known yet
    Given the write path has not read the time zone rules yet
    When the client writes "UPDATE SALES.ORDERS SET CLOSED_AT = CURRENT_TIMESTAMP WHERE ID = 1"
    Then the submission is refused with reason "TIME_ZONE_RULES_NOT_KNOWN", retryable
    And no statement was sent to PostgreSQL
    And the transaction log head is still at position 41

  @id:scn~write-intake.non-deterministic-statement-acceptor-rejects-transaction-with-one-rejected-statement~3
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario: Refuse a whole transaction when one statement is refused
    When the client writes a transaction of "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (3, 'open')" and "UPDATE SALES.ORDERS SET TOTAL = RANDOM() WHERE STATUS = 'open'"
    Then the submission is refused with reason "NON_DETERMINISTIC_VALUES" for statement 2
    And the transaction log head is still at position 41

  @id:scn~write-intake.non-deterministic-statement-acceptor-rejects-an-omitted-column-with-a-per-row-default~2
  # Covers: req~accept-non-deterministic-statements~2
  # Covers: uc~write-intake.non-deterministic-statement-acceptor~1
  Scenario: Refuse a write that leaves out a column whose default cannot be fixed
    Given column SALES.ORDERS.CREATED_IN has the default CURRENT_SESSION
    When the client writes "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (3, 'open')"
    Then the submission is refused with reason "NON_DETERMINISTIC_VALUES"
    And the refusal's detail is "GENERATED_VALUE"
    And the transaction log head is still at position 41

@pending
Feature: session-value-checker
  A client writes through its driver over PostgreSQL's protocol. Every statement on a replicable virtual schema
  runs with the declared session parameters; a client cannot change them, and a session statement that would
  is refused.

  Background:
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"
    And the declared session parameters set NLS_DATE_FORMAT to 'YYYY-MM-DD'
    And client "orders-service" is authenticated with role SGC_GATEWAY_PRODUCER
    And table SALES.ORDERS has a column ORDERED of type DATE

  @id:scn~write-intake.session-value-checker-rejects-another-value-of-a-declared-session-parameter~2
  # Covers: req~same-session-values-everywhere~2
  # Covers: uc~write-intake.session-value-checker~1
  Scenario: Refuse a session statement that sets another value of a declared parameter
    When the client sets "ALTER SESSION SET NLS_DATE_FORMAT = 'DD.MM.YYYY'" and then writes "INSERT INTO SALES.ORDERS (ID, ORDERED) VALUES (2, '02.02.2026')"
    Then the submission is refused with reason "SESSION_PARAMETER_DECLARED" for statement 1
    And the refusal's message names NLS_DATE_FORMAT with its declared value 'YYYY-MM-DD'
    And the transaction log head is still at position 41

  @id:scn~write-intake.session-value-checker-accepts-a-declared-session-value-without-effect~2
  # Covers: req~same-session-values-everywhere~2
  # Covers: uc~write-intake.session-value-checker~1
  Scenario: Accept a session statement that repeats the declared value, without effect
    When the client sets "ALTER SESSION SET NLS_DATE_FORMAT = 'YYYY-MM-DD'" and then writes "INSERT INTO SALES.ORDERS (ID, ORDERED) VALUES (1, '2026-02-01')"
    Then the transaction is acknowledged
    And the INSERT is logged with the version of the declared session parameters

  @id:scn~write-intake.session-value-checker-rejects-an-execution-only-session-parameter~2
  # Covers: req~same-session-values-everywhere~2
  # Covers: uc~write-intake.session-value-checker~1
  Scenario: Refuse an execution-only session parameter, which could have no effect
    When the client sets "ALTER SESSION SET QUERY_TIMEOUT = 30"
    Then the submission is refused with reason "SESSION_PARAMETER_WITHOUT_EFFECT" naming QUERY_TIMEOUT
    And the refusal's message says that the gateway applies writes later on its own connections

  @id:scn~write-intake.session-value-checker-rejects-an-unknown-session-parameter~2
  # Covers: req~same-session-values-everywhere~2
  # Covers: uc~write-intake.session-value-checker~1
  Scenario: Refuse a session statement with an unknown parameter
    When the client sets "ALTER SESSION SET NO_SUCH_PARAMETER = 'x'"
    Then the submission is refused with reason "SESSION_PARAMETER_UNKNOWN" naming NO_SUCH_PARAMETER

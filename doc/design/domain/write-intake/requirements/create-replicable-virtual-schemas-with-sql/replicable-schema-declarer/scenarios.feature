@pending
Feature: replicable-schema-declarer
  A client declares an empty schema on the reference as a replicable virtual schema, through the gateway's PostgreSQL
  protocol, creating it in its own session when the reference does not hold it, and ends the declaration again. Subscribers join the statement with
  add-postgresql-database-subscriptions.

  @id:scn~write-intake.replicable-schema-declarer-declares-a-schema-on-every-database~1
  # Covers: req~create-replicable-virtual-schemas-with-sql~1
  # Covers: uc~write-intake.replicable-schema-declarer~1
  Scenario: Declare a schema that exists empty on the reference
    Given the DBA created the empty schema "SALES" on the reference
    And client "orders-service" holds a write privilege on "SALES"
    When the client sends the gateway statement "CREATE REPLICABLE VIRTUAL SCHEMA SALES USING POSTGRESQL AT REFERENCE"
    Then the schema is declared logged at one journal position with structure version 1
    And "SQL_GATEWAY.SCHEMAS" shows "SALES" on the reference
    And the audit names the statement and the client

  @id:scn~write-intake.replicable-schema-declarer-creates-a-schema-the-reference-does-not-hold~1
  # Covers: req~create-replicable-virtual-schemas-with-sql~1
  # Covers: uc~write-intake.replicable-schema-declarer~1
  Scenario: Create a schema that the reference does not hold, in the client's own session
    Given the reference holds no schema "SALES"
    And client "orders-service" holds the system privilege CREATE SCHEMA
    When the client sends the gateway statement "CREATE REPLICABLE VIRTUAL SCHEMA SALES USING POSTGRESQL AT REFERENCE"
    Then the reference holds the schema "SALES", owned by the client's PostgreSQL user
    And the schema is declared logged at one journal position with structure version 1

  @id:scn~write-intake.replicable-schema-declarer-passes-on-postgresqls-refusal-to-create-a-schema~1
  # Covers: req~create-replicable-virtual-schemas-with-sql~1
  # Covers: uc~write-intake.replicable-schema-declarer~1
  Scenario: Pass on PostgreSQL's refusal to create the schema
    Given the reference holds no schema "SALES"
    And client "reports-script" holds no system privilege CREATE SCHEMA
    When the client sends the gateway statement "CREATE REPLICABLE VIRTUAL SCHEMA SALES USING POSTGRESQL AT REFERENCE"
    Then the client gets PostgreSQL's own refusal of the missing privilege
    And no declaration is in the transaction log

  @id:scn~write-intake.replicable-schema-declarer-refuses-a-schema-that-is-not-empty~1
  # Covers: req~create-replicable-virtual-schemas-with-sql~1
  # Covers: uc~write-intake.replicable-schema-declarer~1
  Scenario: Refuse a schema that already holds tables
    Given the reference holds the schema "SALES" with a table
    And client "orders-service" holds a write privilege on "SALES"
    When the client sends the gateway statement "CREATE REPLICABLE VIRTUAL SCHEMA SALES USING POSTGRESQL AT REFERENCE"
    Then the statement is refused with the reason "REPLICABLE_SCHEMA_NOT_EMPTY"
    And no declaration is in the transaction log

  @id:scn~write-intake.replicable-schema-declarer-refuses-a-database-the-gateway-does-not-know~1
  # Covers: req~create-replicable-virtual-schemas-with-sql~1
  # Covers: uc~write-intake.replicable-schema-declarer~1
  Scenario: Refuse a connection that the gateway does not know
    Given the DBA created the empty schema "SALES" on the reference
    And client "orders-service" holds a write privilege on "SALES"
    When the client sends the gateway statement "CREATE REPLICABLE VIRTUAL SCHEMA SALES USING POSTGRESQL AT REFERENCE, REPLICA_1"
    Then the statement is refused with the reason "REPLICABLE_SCHEMA_DATABASE_UNKNOWN", naming the unknown connection
    And no declaration is in the transaction log

  @id:scn~write-intake.replicable-schema-declarer-refuses-in-a-transaction-or-without-a-write-privilege~1
  # Covers: req~create-replicable-virtual-schemas-with-sql~1
  # Covers: uc~write-intake.replicable-schema-declarer~1
  Scenario Outline: Refuse a declaration inside a transaction or without a write privilege
    Given the DBA created the empty schema "SALES" on the reference
    And <situation>
    When the client sends the gateway statement "CREATE REPLICABLE VIRTUAL SCHEMA SALES USING POSTGRESQL AT REFERENCE"
    Then the statement is refused with the reason "<reason>"

    Examples:
      | situation                                             | reason                                  |
      | client "orders-service" has an open transaction       | VIRTUAL_SCHEMA_STATEMENT_IN_TRANSACTION |
      | client "reports-script" holds only SELECT on "SALES"  | VIRTUAL_SCHEMA_STATEMENT_NOT_PERMITTED  |

  @id:scn~write-intake.replicable-schema-declarer-answers-once-the-schema-is-ready~1
  # Covers: req~create-replicable-virtual-schemas-with-sql~1
  # Covers: uc~write-intake.replicable-schema-declarer~1
  Scenario Outline: Answer a declaration once the schema is ready, or at once with the asynchronous marker
    Given the DBA created the empty schema "SALES" on the reference
    And client "orders-service" holds a write privilege on "SALES"
    When the client sends the gateway statement "<statement>"
    Then the answer comes when "SALES" is <state> on the reference

    Examples:
      | statement                                                                          | state       |
      | CREATE REPLICABLE VIRTUAL SCHEMA SALES USING POSTGRESQL AT REFERENCE                   | READY       |
      | /* sgc: async */ CREATE REPLICABLE VIRTUAL SCHEMA SALES USING POSTGRESQL AT REFERENCE | RECONCILING |

  @id:scn~write-intake.replicable-schema-declarer-refuses-a-schema-already-declared~1
  # Covers: req~create-replicable-virtual-schemas-with-sql~1
  # Covers: uc~write-intake.replicable-schema-declarer~1
  Scenario: Refuse a schema that an earlier statement already declared
    Given "SALES" is a declared replicable virtual schema
    When client "orders-service" sends the gateway statement "CREATE REPLICABLE VIRTUAL SCHEMA SALES USING POSTGRESQL AT REFERENCE"
    Then the statement is refused with the reason "REPLICABLE_SCHEMA_ALREADY_DECLARED"

  @id:scn~write-intake.replicable-schema-declarer-ends-a-declaration~1
  # Covers: req~create-replicable-virtual-schemas-with-sql~1
  # Covers: uc~write-intake.replicable-schema-declarer~1
  Scenario: End the declaration of a replicable virtual schema
    Given "SALES" is a declared replicable virtual schema
    When client "orders-service" sends the gateway statement "DROP REPLICABLE VIRTUAL SCHEMA SALES"
    Then the declaration ends at one journal position
    And "SQL_GATEWAY.SCHEMAS" no longer shows "SALES"

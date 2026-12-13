@pending
Feature: intake-validator
  A client gets a refusal at once, through its driver, for every error that can be known before its transaction is
  logged; nothing of a refused transaction is appended or run.

  Background:
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"
    And client "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    And table SALES.ORDERS has the primary key ID DECIMAL(18,0), the column NOTE VARCHAR(10), and the NOT NULL column STATUS VARCHAR(20)

  @id:scn~write-intake.intake-validator-refuses-a-syntax-error~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse a syntax error in a recognized statement form
    When intake checks "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (7, 'new'"
    Then the submission is refused with reason "INVALID_STATEMENT" for statement 1

  @id:scn~write-intake.intake-validator-refuses-an-unsupported-parameter-position~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse a parameter that PostgreSQL cannot prepare in a DELETE
    When the client submits "DELETE FROM SALES.ORDERS WHERE ID > ?" with the parameter DECIMAL 7
    Then the submission is refused with reason "UNSUPPORTED_PARAMETER_POSITION"

  @id:scn~write-intake.intake-validator-refuses-an-unknown-column~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse an unknown column after reading the table again
    When intake checks "INSERT INTO SALES.ORDERS (ID, STATUS, COLOR) VALUES (7, 'new', 'red')"
    Then the structure of SALES.ORDERS is read again once
    And the submission is refused with reason "UNKNOWN_OBJECT" naming the column COLOR

  @id:scn~write-intake.intake-validator-accepts-a-column-added-after-caching~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Accept a column that was added after the structure was cached
    Given a migration added the column SALES.ORDERS.CHANNEL after the structure was cached
    When intake checks "INSERT INTO SALES.ORDERS (ID, STATUS, CHANNEL) VALUES (7, 'new', 'web')"
    Then the structure of SALES.ORDERS is read again once
    And the transaction is acknowledged

  @id:scn~write-intake.intake-validator-refuses-a-table-outside-the-logged-scope~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse a logged write that reads a schema outside the logged scope
    Given the access model declares schema SALES and not schema BILLING
    When intake checks "INSERT INTO SALES.ORDERS (ID, STATUS) SELECT ID, 'new' FROM BILLING.INVOICES"
    Then the submission is refused with reason "CONFIGURATIONS_MIXED" naming BILLING

  @id:scn~write-intake.intake-validator-refuses-a-value-that-does-not-fit~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario Outline: Refuse a value that cannot fit its column, without naming the value
    When the client submits "INSERT INTO SALES.ORDERS (ID, STATUS, NOTE) VALUES (?, 'new', ?)" with the parameters <id> and <note>
    Then the submission is refused with reason "INVALID_VALUE" naming the column <column> and statement 1
    And neither the answer nor the log contains the value

    Examples:
      | id                          | note                    | column |
      | DECIMAL 7                   | VARCHAR 'eleven chars!' | NOTE   |
      | DECIMAL 1234567890123456789 | VARCHAR 'ok'            | ID     |

  @id:scn~write-intake.intake-validator-refuses-null-for-a-not-null-column~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario Outline: Refuse NULL or an empty string for a NOT NULL column
    When intake checks "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (7, <status>)"
    Then the submission is refused with reason "INVALID_VALUE" naming the column STATUS

    Examples:
      | status |
      | NULL   |
      | ''     |

  @id:scn~write-intake.intake-validator-refuses-a-duplicate-key-in-a-statement~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse a key repeated inside one statement
    When intake checks "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (42, 'a'), (42, 'b')"
    Then the submission is refused with reason "DUPLICATE_KEY_IN_STATEMENT"

  @id:scn~write-intake.intake-validator-refuses-a-key-inserted-twice-in-a-transaction~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse a key inserted twice in one transaction
    When intake checks a transaction of "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (42, 'a')" and "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (42, 'b')"
    Then the submission is refused with reason "DUPLICATE_KEY_IN_TRANSACTION" for statement 2

  @id:scn~write-intake.intake-validator-warns-about-a-child-before-its-parent~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Warn about a child inserted before its parent in one transaction
    Given table SALES.ORDER_ITEMS has a foreign key ORDER_ID to SALES.ORDERS
    When intake checks a transaction of "INSERT INTO SALES.ORDER_ITEMS (ID, ORDER_ID) VALUES (1, 42)" and "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (42, 'new')"
    Then the transaction is acknowledged with the warning "FOREIGN_KEY_ORDER"

  @id:scn~write-intake.intake-validator-asks-to-retry-while-metadata-is-unknown~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Ask to retry a statement that needs metadata while the reference is down
    Given the structure of SALES.SHIPMENTS is not cached and the reference is down
    When intake checks "INSERT INTO SALES.SHIPMENTS VALUES (1, 'x')"
    Then the submission is refused with reason "TABLE_METADATA_NOT_KNOWN", retryable

  @id:scn~write-intake.intake-validator-refuses-a-table-without-a-key~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse a transaction that writes a table without a primary key
    Given the administrator set journal.require-key to true
    And table SALES.EVENTS has no primary key
    When intake checks a transaction of "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (7, 'new')" and "DELETE FROM SALES.EVENTS WHERE PAYLOAD = 'x'"
    Then the submission is refused with reason "TABLE_WITHOUT_KEY" naming the table SALES.EVENTS for statement 2
    And the transaction log head is still at position 41

  @id:scn~write-intake.intake-validator-refuses-a-table-with-a-disabled-key~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Count a disabled primary key as no key
    Given the administrator set journal.require-key to true
    And table SALES.DRAFTS has the primary key ID, which is disabled
    When intake checks "INSERT INTO SALES.DRAFTS (ID) VALUES (1)"
    Then the submission is refused with reason "TABLE_WITHOUT_KEY" naming the table SALES.DRAFTS

  @id:scn~write-intake.intake-validator-accepts-an-exempt-table~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Accept a write to a table the administrator exempted
    Given the administrator set journal.require-key to true
    And table SALES.EVENTS has no primary key
    And the administrator set journal.require-key.exempt-tables to "SALES.EVENTS"
    When intake checks "DELETE FROM SALES.EVENTS WHERE PAYLOAD = 'x'"
    Then the transaction is acknowledged

  @id:scn~write-intake.intake-validator-accepts-a-table-without-a-key-by-default~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Accept a write to a table without a primary key by default
    Given table SALES.EVENTS has no primary key
    When intake checks "DELETE FROM SALES.EVENTS WHERE PAYLOAD = 'x'"
    Then the transaction is acknowledged

  @id:scn~write-intake.intake-validator-refuses-a-transaction-mixing-logged-and-direct-writes~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse a transaction that writes a logged table and a direct schema
    Given STAGING is a direct schema
    When intake checks a transaction of "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (7, 'new')" and "INSERT INTO STAGING.RAW (A) VALUES (1)"
    Then the submission is refused with reason "CONFIGURATIONS_MIXED" naming STAGING for statement 2
    And the transaction log head is still at position 41

  @id:scn~write-intake.intake-validator-refuses-an-import-into-a-logged-table~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse an IMPORT into a logged table
    When intake checks "IMPORT INTO SALES.ORDERS FROM CSV AT 'https://files.example.com' FILE 'orders.csv'"
    Then the submission is refused with reason "NOT_TRANSACTIONAL" naming the table SALES.ORDERS

  @id:scn~write-intake.intake-validator-refuses-an-export-into-a-database~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse an EXPORT into a database and delegate one to a file
    When intake checks "EXPORT SALES.ORDERS INTO EXA AT ARCHIVE TABLE ARCHIVE.ORDERS"
    Then the submission is refused with reason "NOT_TRANSACTIONAL"
    When intake checks "EXPORT SALES.ORDERS INTO CSV AT 'https://files.example.com' FILE 'orders.csv'"
    Then the statement takes the route "DELEGATE" with statement class "EXTERNAL"

  @id:scn~write-intake.intake-validator-refuses-a-local-file~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse an IMPORT from a file on the gateway's machine
    Given STAGING is a direct schema
    When intake checks "IMPORT INTO STAGING.RAW FROM LOCAL CSV FILE '/run/secrets/password'"
    Then the submission is refused with reason "LOCAL_FILE_NOT_ALLOWED"

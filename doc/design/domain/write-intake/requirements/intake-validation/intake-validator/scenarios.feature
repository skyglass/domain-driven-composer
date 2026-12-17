Feature: intake-validator
  A client gets a refusal at once, in PostgreSQL's own words, for every error that PostgreSQL would certainly raise and
  that can be known before its write is buffered; whatever the checks cannot judge passes, and PostgreSQL decides.

  Background:
    Given the DBA created role "teller" with a password and its grants on schemas "accounts" and "transfers"
    And the gateway's apply login may write the schema "transfers" of reference "rewind-bank"
    And the DBA gave the gateway the catalog login of reference "rewind-bank"

  @id:scn~write-intake.intake-validator-refuses-an-unknown-table~1
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  # Needs: at
  Scenario: Refuse a table that does not exist
    When the teller sends "/* sgc: async */ INSERT INTO transfers.transfr (id, amount) VALUES (7, 10)" through the gateway
    Then the gateway refuses it with SQLSTATE "42P01" naming "transfr"
    And PostgreSQL refuses the same statement directly with SQLSTATE "42P01"
    And the counter "sgc.intake.refused" with check "unknown-table" rose by 1

  @id:scn~write-intake.intake-validator-refuses-an-unknown-column~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  # Needs: at
  Scenario: Refuse an unknown column after reading the table again
    Given the gateway cached the structure of "transfers.transfer"
    When the teller sends "/* sgc: async */ INSERT INTO transfers.transfer (id, amount, colour) VALUES (7, 10, 'red')" through the gateway
    Then the gateway read the structure of "transfers.transfer" again once
    And the gateway refuses it with SQLSTATE "42703" naming "colour"
    And PostgreSQL refuses the same statement directly with SQLSTATE "42703"

  @id:scn~write-intake.intake-validator-accepts-a-column-added-after-caching~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  # Needs: at
  Scenario: Accept a column that was added after the structure was cached
    Given the gateway cached the structure of "transfers.transfer"
    And the DBA added the column "note text" to "transfers.transfer" directly
    When the teller sends "/* sgc: async */ INSERT INTO transfers.transfer (id, amount, note) VALUES (7, 10, 'rent')" through the gateway
    Then the gateway read the structure of "transfers.transfer" again once
    And the statement passes the intake checks

  @id:scn~write-intake.intake-validator-refuses-an-unknown-function~1
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  # Needs: at
  Scenario Outline: Refuse a function that no function of its name and number of arguments matches
    When the teller sends "<statement>" through the gateway
    Then the gateway refuses it with SQLSTATE "42883" naming "<function>"
    And PostgreSQL refuses the same statement directly with SQLSTATE "42883"

    Examples:
      | statement                                                          | function |
      | /* sgc: async */ UPDATE transfers.transfer SET amount = roundd(amount) WHERE id = 7 | roundd   |
      | /* sgc: async */ UPDATE transfers.transfer SET amount = round(amount, 2, 3) WHERE id = 7 | round    |

  @id:scn~write-intake.intake-validator-refuses-an-ambiguous-column~1
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  # Needs: at
  Scenario: Refuse a column name that two tables of the statement share
    Given the DBA created the table "transfers.fee (id integer, amount numeric)"
    When the teller sends "/* sgc: async */ UPDATE transfers.transfer SET amount = 1 FROM transfers.fee WHERE id = 7" through the gateway
    Then the gateway refuses it with SQLSTATE "42702" naming "id"
    And PostgreSQL refuses the same statement directly with SQLSTATE "42702"

  @id:scn~write-intake.intake-validator-refuses-an-expression-its-column-cannot-take~1
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  # Needs: at
  Scenario: Refuse an expression whose type its column cannot take
    When the teller sends "/* sgc: async */ UPDATE transfers.transfer SET amount = true WHERE id = 7" through the gateway
    Then the gateway refuses it with SQLSTATE "42804" naming "amount"
    And PostgreSQL refuses the same statement directly with SQLSTATE "42804"
    And the counter "sgc.intake.refused" with check "type" rose by 1

  @id:scn~write-intake.intake-validator-refuses-a-literal-its-column-cannot-read~1
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  # Needs: at
  Scenario: Refuse a deposit whose amount is text that is not a number, without repeating the text
    When the teller sends "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (7, 'eleven')" through the gateway
    Then the gateway refuses it with SQLSTATE "22P02" naming "amount"
    And the refusal does not contain "eleven"
    And PostgreSQL refuses the same statement directly with SQLSTATE "22P02"
    And the counter "sgc.intake.refused" with check "value" rose by 1

  @id:scn~write-intake.intake-validator-parses-a-statement-text-once~1
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  # Needs: at
  Scenario: Parse a statement text once and serve it from the analysis cache afterwards
    When the teller sends an update of "transfers.transfer" it has not sent before through the gateway 3 times in one session
    Then the counter "sgc.intake.analysis.cache" with result "miss" rose by 1
    And the counter "sgc.intake.analysis.cache" with result "hit" rose by 2

  @id:scn~write-intake.intake-validator-passes-what-it-cannot-judge~1
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  # Needs: at
  Scenario: Pass a statement whose names the checks cannot resolve
    When the teller sends "/* sgc: async */ WITH late AS (SELECT 7 AS colour) UPDATE transfers.transfer SET amount = 1 WHERE id IN (SELECT colour FROM late)" through the gateway
    Then the intake checks pass it, and the grant check refuses it with SQLSTATE "0A000" and error code "E-SGC-126"

  @id:scn~write-intake.intake-validator-refuses-a-statement-nested-too-deeply~1
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  # Needs: at
  Scenario: Refuse a statement nested deeper than the limit before it is parsed
    When the teller sends a SELECT on "accounts.account" nested 1 level deeper than "sgc.gateway.intake.max-expression-depth" through the gateway
    Then the gateway refuses it with SQLSTATE "54001" naming "sgc.gateway.intake.max-expression-depth"

  @pending @id:scn~write-intake.intake-validator-refuses-a-syntax-error~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse a syntax error in a recognized statement form
    When intake checks "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (7, 'new'"
    Then the submission is refused with reason "INVALID_STATEMENT" for statement 1

  @pending @id:scn~write-intake.intake-validator-refuses-an-unsupported-parameter-position~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse a parameter that PostgreSQL cannot prepare in a DELETE
    When the client submits "DELETE FROM SALES.ORDERS WHERE ID > ?" with the parameter DECIMAL 7
    Then the submission is refused with reason "UNSUPPORTED_PARAMETER_POSITION"

  @pending @id:scn~write-intake.intake-validator-refuses-a-table-outside-the-logged-scope~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse a logged write that reads a schema outside the logged scope
    Given the access model declares schema SALES and not schema BILLING
    When intake checks "INSERT INTO SALES.ORDERS (ID, STATUS) SELECT ID, 'new' FROM BILLING.INVOICES"
    Then the submission is refused with reason "CONFIGURATIONS_MIXED" naming BILLING

  @pending @id:scn~write-intake.intake-validator-refuses-a-value-that-does-not-fit~2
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

  @pending @id:scn~write-intake.intake-validator-refuses-null-for-a-not-null-column~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario Outline: Refuse NULL or an empty string for a NOT NULL column
    When intake checks "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (7, <status>)"
    Then the submission is refused with reason "INVALID_VALUE" naming the column STATUS

    Examples:
      | status |
      | NULL   |
      | ''     |

  @pending @id:scn~write-intake.intake-validator-refuses-a-duplicate-key-in-a-statement~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse a key repeated inside one statement
    When intake checks "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (42, 'a'), (42, 'b')"
    Then the submission is refused with reason "DUPLICATE_KEY_IN_STATEMENT"

  @pending @id:scn~write-intake.intake-validator-refuses-a-key-inserted-twice-in-a-transaction~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse a key inserted twice in one transaction
    When intake checks a transaction of "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (42, 'a')" and "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (42, 'b')"
    Then the submission is refused with reason "DUPLICATE_KEY_IN_TRANSACTION" for statement 2

  @pending @id:scn~write-intake.intake-validator-warns-about-a-child-before-its-parent~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Warn about a child inserted before its parent in one transaction
    Given table SALES.ORDER_ITEMS has a foreign key ORDER_ID to SALES.ORDERS
    When intake checks a transaction of "INSERT INTO SALES.ORDER_ITEMS (ID, ORDER_ID) VALUES (1, 42)" and "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (42, 'new')"
    Then the transaction is acknowledged with the warning "FOREIGN_KEY_ORDER"

  @pending @id:scn~write-intake.intake-validator-asks-to-retry-while-metadata-is-unknown~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Ask to retry a statement that needs metadata while the reference is down
    Given the structure of SALES.SHIPMENTS is not cached and the reference is down
    When intake checks "INSERT INTO SALES.SHIPMENTS VALUES (1, 'x')"
    Then the submission is refused with reason "TABLE_METADATA_NOT_KNOWN", retryable

  @pending @id:scn~write-intake.intake-validator-refuses-a-table-without-a-key~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse a transaction that writes a table without a primary key
    Given the administrator set journal.require-key to true
    And table SALES.EVENTS has no primary key
    When intake checks a transaction of "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (7, 'new')" and "DELETE FROM SALES.EVENTS WHERE PAYLOAD = 'x'"
    Then the submission is refused with reason "TABLE_WITHOUT_KEY" naming the table SALES.EVENTS for statement 2
    And the transaction log head is still at position 41

  @pending @id:scn~write-intake.intake-validator-refuses-a-table-with-a-disabled-key~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Count a disabled primary key as no key
    Given the administrator set journal.require-key to true
    And table SALES.DRAFTS has the primary key ID, which is disabled
    When intake checks "INSERT INTO SALES.DRAFTS (ID) VALUES (1)"
    Then the submission is refused with reason "TABLE_WITHOUT_KEY" naming the table SALES.DRAFTS

  @pending @id:scn~write-intake.intake-validator-accepts-an-exempt-table~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Accept a write to a table the administrator exempted
    Given the administrator set journal.require-key to true
    And table SALES.EVENTS has no primary key
    And the administrator set journal.require-key.exempt-tables to "SALES.EVENTS"
    When intake checks "DELETE FROM SALES.EVENTS WHERE PAYLOAD = 'x'"
    Then the transaction is acknowledged

  @pending @id:scn~write-intake.intake-validator-accepts-a-table-without-a-key-by-default~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Accept a write to a table without a primary key by default
    Given table SALES.EVENTS has no primary key
    When intake checks "DELETE FROM SALES.EVENTS WHERE PAYLOAD = 'x'"
    Then the transaction is acknowledged

  @pending @id:scn~write-intake.intake-validator-refuses-a-transaction-mixing-logged-and-direct-writes~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse a transaction that writes a logged table and a direct schema
    Given STAGING is a direct schema
    When intake checks a transaction of "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (7, 'new')" and "INSERT INTO STAGING.RAW (A) VALUES (1)"
    Then the submission is refused with reason "CONFIGURATIONS_MIXED" naming STAGING for statement 2
    And the transaction log head is still at position 41

  @pending @id:scn~write-intake.intake-validator-refuses-an-import-into-a-logged-table~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse an IMPORT into a logged table
    When intake checks "IMPORT INTO SALES.ORDERS FROM CSV AT 'https://files.example.com' FILE 'orders.csv'"
    Then the submission is refused with reason "NOT_TRANSACTIONAL" naming the table SALES.ORDERS

  @pending @id:scn~write-intake.intake-validator-refuses-an-export-into-a-database~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse an EXPORT into a database and delegate one to a file
    When intake checks "EXPORT SALES.ORDERS INTO EXA AT ARCHIVE TABLE ARCHIVE.ORDERS"
    Then the submission is refused with reason "NOT_TRANSACTIONAL"
    When intake checks "EXPORT SALES.ORDERS INTO CSV AT 'https://files.example.com' FILE 'orders.csv'"
    Then the statement takes the route "DELEGATE" with statement class "EXTERNAL"

  @pending @id:scn~write-intake.intake-validator-refuses-a-local-file~2
  # Covers: req~intake-validation~1
  # Covers: uc~write-intake.intake-validator~1
  Scenario: Refuse an IMPORT from a file on the gateway's machine
    Given STAGING is a direct schema
    When intake checks "IMPORT INTO STAGING.RAW FROM LOCAL CSV FILE '/run/secrets/password'"
    Then the submission is refused with reason "LOCAL_FILE_NOT_ALLOWED"

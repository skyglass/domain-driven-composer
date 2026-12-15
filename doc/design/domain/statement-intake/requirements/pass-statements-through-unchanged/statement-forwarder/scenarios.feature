Feature: statement-forwarder
  Every statement a client sends through the gateway must reach the reference database unchanged, and its result, error, and transaction behavior must reach the client as if it had connected to the database directly; a statement whose route the gateway does not serve yet is answered as a database error that names the gateway's error code.

  Background:
    Given the DBA created role "teller" with a password and its grants on schemas "accounts" and "transfers"
    And the DBA declared schema "accounts" with "CREATE GATEWAY SCHEMA accounts" through the gateway
    And schema "transfers" is configured as "REPLICABLE" on reference "rewind-bank"
    And table "accounts.account" holds 3 rows

  @id:scn~statement-intake.statement-forwarder-returns-the-same-result-as-the-database~1
  # Covers: req~pass-statements-through-unchanged~1
  # Covers: uc~statement-intake.statement-forwarder~1
  # Needs: at
  Scenario: Return the same result as the database
    When the teller runs "SELECT count(*) FROM accounts.account" through the gateway
    Then the result is 3, as when the teller connects to the database directly

  @id:scn~statement-intake.statement-forwarder-returns-the-databases-error-unchanged~1
  # Covers: req~pass-statements-through-unchanged~1
  # Covers: uc~statement-intake.statement-forwarder~1
  # Needs: at
  Scenario: Return the database's error unchanged
    When the teller runs "SELECT * FROM accounts.missing_table" through the gateway
    Then the error has the database's SQLSTATE "42P01" and message, as when the teller connects directly

  @id:scn~statement-intake.statement-forwarder-keeps-a-transaction-across-statements~1
  # Covers: req~pass-statements-through-unchanged~1
  # Covers: uc~statement-intake.statement-forwarder~1
  # Needs: at
  Scenario: Keep a transaction across statements
    When the teller begins a transaction, inserts a row into "accounts.account", and rolls back through the gateway
    Then table "accounts.account" still holds 3 rows

  @id:scn~statement-intake.statement-forwarder-refuses-a-route-not-served-yet-as-a-database-error~1
  # Covers: req~pass-statements-through-unchanged~1
  # Covers: uc~statement-intake.statement-forwarder~1
  # Needs: at
  Scenario: Refuse a route not served yet as a database error, and go on
    When the teller runs "INSERT INTO transfers.transfer (id, amount) VALUES (1, 10)" through the gateway
    Then the error has SQLSTATE "0A000" and a message with error code "E-SGC-20" and its mitigation
    And the teller's next statement "SELECT count(*) FROM accounts.account" in the same session returns 3

  @id:scn~statement-intake.statement-forwarder-routes-an-unqualified-statement-by-the-search-path~1
  # Covers: req~pass-statements-through-unchanged~1
  # Covers: uc~statement-intake.statement-forwarder~1
  # Needs: at
  Scenario: Route an unqualified statement by the search path the client set
    When the teller runs "SET search_path TO transfers" and then "INSERT INTO transfer (id, amount) VALUES (1, 10)" through the gateway
    Then the error has SQLSTATE "0A000" and a message with error code "E-SGC-20" naming schema "transfers"

  @id:scn~statement-intake.statement-forwarder-reaches-the-reference-the-database-parameter-names~1
  # Covers: req~pass-statements-through-unchanged~1
  # Covers: uc~statement-intake.statement-forwarder~1
  # Needs: at
  Scenario Outline: Reach the reference the login's database names
    When the teller connects through the gateway to database "<database>" and runs "SELECT current_database()"
    Then the result is the database of reference "<reference>"

    Examples:
      | database    | reference   |
      | rewind-bank | rewind-bank |
      | reference   | reference   |

  @id:scn~statement-intake.statement-forwarder-keeps-a-secret-in-a-statement-out-of-every-output~1
  # Covers: req~pass-statements-through-unchanged~1
  # Covers: uc~statement-intake.statement-forwarder~1
  # Needs: at
  Scenario: Keep a secret in a statement out of the gateway's output
    When the teller runs "ALTER ROLE teller PASSWORD" with a canary and "SELECT" of the canary through the gateway
    Then the canary appears in no log line, console output, or metric of the gateway

  @id:scn~statement-intake.statement-forwarder-runs-rewind-banks-transfer-in-one-transaction~1
  # Covers: req~pass-statements-through-unchanged~1
  # Covers: uc~statement-intake.statement-forwarder~1
  # Needs: at
  Scenario: Run Rewind Bank's teller's work in one transaction through the gateway
    Given schema "transfers" is configured as "PASS_THROUGH" on reference "rewind-bank"
    When the teller opens account 10, deposits 100, and transfers 30 to account 11 in one transaction through the gateway
    Then account 10 holds 70, account 11 holds 30, and the transfer is recorded, as the database shows directly

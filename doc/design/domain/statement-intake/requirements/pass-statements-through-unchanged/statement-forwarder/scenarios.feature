@pending
Feature: statement-forwarder
  Every statement a client sends through the gateway must reach the reference database unchanged, and its result, error, and transaction behavior must reach the client as if it had connected to the database directly.

  @id:scn~statement-intake.statement-forwarder-returns-the-same-result-as-the-database~1
  # Covers: req~pass-statements-through-unchanged~1
  # Covers: uc~statement-intake.statement-forwarder~1
  Scenario: Return the same result as the database
    Given table "customer" holds 3 rows
    When the client runs "SELECT count(*) FROM customer" through the gateway
    Then the result is 3, as when it connects to the database directly

  @id:scn~statement-intake.statement-forwarder-returns-the-databases-error-unchanged~1
  # Covers: req~pass-statements-through-unchanged~1
  # Covers: uc~statement-intake.statement-forwarder~1
  Scenario: Return the database's error unchanged
    When the client runs "SELECT * FROM missing_table" through the gateway
    Then the error has the database's SQLSTATE "42P01" and message

  @id:scn~statement-intake.statement-forwarder-keeps-a-transaction-across-statements~1
  # Covers: req~pass-statements-through-unchanged~1
  # Covers: uc~statement-intake.statement-forwarder~1
  Scenario: Keep a transaction across statements
    When the client begins a transaction, inserts a row, and rolls back through the gateway
    Then the row does not exist

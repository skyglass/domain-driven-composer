Feature: statement-route-resolver
  Every statement takes the route of the schemas it names, by their configuration.

  Background:
    Given schema "accounts" is configured as "PASS_THROUGH" on reference "bank"
    And schema "transfers" is configured as "BUFFERED" on reference "bank"
    And schema "ledger" is configured as "REPLICABLE" on reference "bank"

  @id:scn~statement-intake.statement-route-resolver-passes-a-statement-through-to-its-schemas-reference~1
  # Covers: req~route-each-statement-by-its-schemas-configuration~1
  # Covers: uc~statement-intake.statement-route-resolver~1
  # Needs: at
  Scenario: Pass a statement on a configured schema through to its reference
    When a session on schema "public" routes "UPDATE accounts.account SET balance = balance - 10 WHERE id = 42"
    Then the statement passes through to reference "bank"
    And the counter "ddc.gateway.statement.route" with route "PASS_THROUGH" and schema "accounts" rose by 1

  @id:scn~statement-intake.statement-route-resolver-passes-an-undeclared-schema-through-to-the-default-reference~1
  # Covers: req~route-each-statement-by-its-schemas-configuration~1
  # Covers: uc~statement-intake.statement-route-resolver~1
  # Needs: at
  Scenario: Pass a statement on a schema without a configuration through to the default reference
    When a session on schema "public" routes "INSERT INTO reporting.daily_balance (day, total) VALUES (current_date, 0)"
    Then the statement passes through to reference "reference"

  @id:scn~statement-intake.statement-route-resolver-routes-an-unqualified-name-by-the-sessions-schema~1
  # Covers: req~route-each-statement-by-its-schemas-configuration~1
  # Covers: uc~statement-intake.statement-route-resolver~1
  # Needs: at
  Scenario: Route an unqualified name by the session's schema
    When a session on schema "accounts" routes "SELECT a.id, t.amount FROM account a JOIN accounts.account_owner t ON t.id = a.id"
    Then the statement passes through to reference "bank"

  @id:scn~statement-intake.statement-route-resolver-refuses-a-route-whose-path-is-not-available-yet~1
  # Covers: req~route-each-statement-by-its-schemas-configuration~1
  # Covers: uc~statement-intake.statement-route-resolver~1
  # Needs: at
  Scenario Outline: Refuse a route whose path is not available yet
    When a session on schema "public" routes "<statement>"
    Then the statement is refused with error code "E-DDC-20" naming the route "<route>" and the issue "<issue>"

    Examples:
      | statement                                       | route     | issue                                                  |
      | DELETE FROM ledger.entry WHERE id = 1           | REPLICATE | replicate-a-replicable-schema-to-a-subscriber-database |
      | /* ddc: async */ DELETE FROM ledger.entry WHERE id = 1 | REPLICATE | replicate-a-replicable-schema-to-a-subscriber-database |

  @id:scn~statement-intake.statement-route-resolver-routes-a-statement-outside-the-grammar-by-the-sessions-schema~1
  # Covers: req~route-each-statement-by-its-schemas-configuration~1
  # Covers: uc~statement-intake.statement-route-resolver~1
  # Needs: at
  Scenario Outline: Route a statement outside the grammar as a write on the session's schema
    When a session on schema "<schema>" routes "CALL close_month()"
    Then the statement <outcome>

    Examples:
      | schema    | outcome                                                                                                          |
      | accounts  | passes through to reference "bank"                                                                               |
      | transfers | passes through to reference "bank"                                                                               |
      | ledger    | is refused with error code "E-DDC-20" naming the route "REPLICATE" and the issue "replicate-a-replicable-schema-to-a-subscriber-database" |

  @id:scn~statement-intake.statement-route-resolver-routes-the-next-statement-by-a-changed-configuration~1
  # Covers: req~route-each-statement-by-its-schemas-configuration~1
  # Covers: uc~statement-intake.statement-route-resolver~1
  # Needs: at
  Scenario: Route the next statement by a changed configuration, and audit the change
    Given a session on schema "public" routed "INSERT INTO accounts.account (id) VALUES (7)" through to reference "bank"
    When schema "accounts" is configured as "REPLICABLE" on reference "bank"
    And a session on schema "public" routes "INSERT INTO accounts.account (id) VALUES (8)"
    Then the statement is refused with error code "E-DDC-20" naming the route "REPLICATE" and the issue "replicate-a-replicable-schema-to-a-subscriber-database"
    And the audit of schema "accounts" shows "- -> PASS_THROUGH, PASS_THROUGH -> REPLICABLE"

  @id:scn~statement-intake.statement-route-resolver-routes-rewind-banks-statements-by-its-schema-configurations~1
  # Covers: req~route-each-statement-by-its-schemas-configuration~1
  # Covers: uc~statement-intake.statement-route-resolver~1
  # Needs: at
  Scenario: Route Rewind Bank's statements by its schema configurations
    Given Rewind Bank's DBA declares its schemas with SQL through the gateway on reference "rewind-bank", instead of the configurations above:
      | schema    | statement                       |
      | accounts  | CREATE GATEWAY SCHEMA accounts  |
      | transfers | CREATE GATEWAY SCHEMA transfers |
      | reporting | CREATE GATEWAY SCHEMA reporting |
    When a session on schema "accounts" routes "INSERT INTO transfers.transfer (id, amount) SELECT 't-1', balance FROM account WHERE id = 'acc-42'"
    Then the statement passes through to reference "rewind-bank"
    And the counter "ddc.gateway.statement.route" with route "PASS_THROUGH" and schema "transfers" rose by 1

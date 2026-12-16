Feature: schema-declarer
  A schema needs no declaration: the DBA creates it with its roles and grants, and the gateway passes it through; a client that still sends a removed declaration statement is refused with an error code whose mitigation says so, and nothing changes.

  Background:
    Given the DBA created role "teller" with a password, and schema "accounts" owned by "teller"
    And the teller is logged in through the gateway on database "rewind-bank"

  @id:scn~statement-intake.schema-declarer-refuses-a-removed-declaration-statement~1
  # Covers: req~declare-each-schemas-configuration~2
  # Covers: uc~statement-intake.schema-declarer~1
  # Needs: at
  Scenario Outline: Refuse a removed declaration statement, and change nothing
    When the teller runs "<statement>"
    Then the statement is refused with SQLSTATE "0A000" and error code "E-SGC-118", whose mitigation says that a schema needs no declaration
    And schema "accounts" has no declaration and no audit row

    Examples:
      | statement                                                       |
      | CREATE GATEWAY SCHEMA accounts                                  |
      | CREATE GATEWAY SCHEMA accounts USING POSTGRESQL AT \"rewind-bank\" |
      | DROP GATEWAY SCHEMA accounts                                    |

  @id:scn~statement-intake.schema-declarer-refuses-a-removed-declaration-statement-inside-a-transaction~1
  # Covers: req~declare-each-schemas-configuration~2
  # Covers: uc~statement-intake.schema-declarer~1
  # Needs: at
  Scenario: Refuse a removed declaration statement inside a transaction the same way
    When the teller runs "CREATE GATEWAY SCHEMA accounts" inside a transaction
    Then the statement is refused with SQLSTATE "0A000" and error code "E-SGC-118", whose mitigation says that a schema needs no declaration
    And schema "accounts" has no declaration and no audit row

  @id:scn~statement-intake.schema-declarer-passes-a-schema-the-dba-created-through-without-a-declaration~1
  # Covers: req~declare-each-schemas-configuration~2
  # Covers: uc~statement-intake.schema-declarer~1
  # Needs: at
  Scenario: Pass a schema the DBA created through without a declaration
    When the teller runs "CREATE GATEWAY SCHEMA accounts"
    Then the statement is refused with SQLSTATE "0A000" and error code "E-SGC-118", whose mitigation says that a schema needs no declaration
    And the teller's "CREATE TABLE accounts.note (id INT)" still completes through the gateway on reference "rewind-bank"

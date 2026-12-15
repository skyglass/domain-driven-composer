Feature: schema-declarer
  The owner of a schema, or the DBA, must be able to declare with SQL through the gateway how the gateway treats the schema, and end the declaration, in the client's own session; PostgreSQL decides who may, and every declaration and its end is audited with the client's role.

  Background:
    Given the DBA created role "teller" with a password, and schema "accounts" owned by "teller"
    And the teller is logged in through the gateway on database "rewind-bank"

  @id:scn~statement-intake.schema-declarer-declares-an-owned-schema~1
  # Covers: req~declare-each-schemas-configuration~1
  # Covers: uc~statement-intake.schema-declarer~1
  # Needs: at
  Scenario: Declare an owned schema, and route the next transaction on every instance by it
    When the teller runs "CREATE GATEWAY SCHEMA accounts USING POSTGRESQL AT \"rewind-bank\""
    Then the statement completes, with no rows
    And schema "accounts" is declared as "PASS_THROUGH" on reference "rewind-bank" by "teller", with its audit row
    And the next transaction on another instance takes the route "PASS_THROUGH" for schema "accounts"

  @id:scn~statement-intake.schema-declarer-refuses-a-role-that-neither-owns-nor-administers-the-schema~1
  # Covers: req~declare-each-schemas-configuration~1
  # Covers: uc~statement-intake.schema-declarer~1
  # Needs: at
  Scenario: Refuse a role that neither owns nor administers the schema, and write nothing
    Given the DBA created role "auditor" with a password and USAGE on schema "accounts"
    When the auditor runs "CREATE GATEWAY SCHEMA accounts" through the gateway
    Then the statement is refused with SQLSTATE "42501" and an error code naming schema "accounts"
    And schema "accounts" has no declaration and no audit row

  @id:scn~statement-intake.schema-declarer-creates-a-schema-that-does-not-exist-yet~1
  # Covers: req~declare-each-schemas-configuration~1
  # Covers: uc~statement-intake.schema-declarer~1
  # Needs: at
  Scenario: Create a schema that does not exist yet, as the role's grants allow
    Given the DBA granted CREATE on database "rewind-bank" to "teller"
    When the teller runs "CREATE GATEWAY SCHEMA reporting"
    Then schema "reporting" exists on the reference, owned by "teller"
    And schema "reporting" is declared as "PASS_THROUGH" on reference "rewind-bank" by "teller", with its audit row

  @id:scn~statement-intake.schema-declarer-refuses-a-declaration-inside-a-transaction~1
  # Covers: req~declare-each-schemas-configuration~1
  # Covers: uc~statement-intake.schema-declarer~1
  # Needs: at
  Scenario: Refuse a declaration inside a transaction
    When the teller runs "CREATE GATEWAY SCHEMA accounts" inside a transaction
    Then the statement is refused with SQLSTATE "25001" and an error code whose mitigation says to run it outside a transaction
    And schema "accounts" has no declaration and no audit row

  @id:scn~statement-intake.schema-declarer-refuses-another-reference-than-the-sessions~1
  # Covers: req~declare-each-schemas-configuration~1
  # Covers: uc~statement-intake.schema-declarer~1
  # Needs: at
  Scenario: Refuse a declaration on another reference than the session's
    When the teller runs "CREATE GATEWAY SCHEMA accounts USING POSTGRESQL AT reference"
    Then the statement is refused with an error code "E-SGC-28" naming reference "reference" and the session's reference "rewind-bank"

  @id:scn~statement-intake.schema-declarer-refuses-a-second-declaration~1
  # Covers: req~declare-each-schemas-configuration~1
  # Covers: uc~statement-intake.schema-declarer~1
  # Needs: at
  Scenario: Refuse a second declaration of the same schema
    Given the teller declared schema "accounts"
    When the teller runs "CREATE GATEWAY SCHEMA accounts"
    Then the statement is refused with SQLSTATE "42710" and an error code naming schema "accounts"

  @id:scn~statement-intake.schema-declarer-ends-a-declaration~1
  # Covers: req~declare-each-schemas-configuration~1
  # Covers: uc~statement-intake.schema-declarer~1
  # Needs: at
  Scenario: End a declaration, and fall back to passing through to the default reference
    Given the teller declared schema "accounts"
    When the teller runs "DROP GATEWAY SCHEMA accounts"
    Then the statement completes, with no rows
    And schema "accounts" has no declaration, and its audit row records the drop by "teller"
    And the next transaction takes the route "PASS_THROUGH" to the default reference for schema "accounts"

  @id:scn~statement-intake.schema-declarer-refuses-to-end-an-undeclared-schema~1
  # Covers: req~declare-each-schemas-configuration~1
  # Covers: uc~statement-intake.schema-declarer~1
  # Needs: at
  Scenario: Refuse to end the declaration of an undeclared schema
    When the teller runs "DROP GATEWAY SCHEMA accounts"
    Then the statement is refused with SQLSTATE "3F000" and an error code naming schema "accounts"

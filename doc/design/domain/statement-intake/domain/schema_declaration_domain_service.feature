@domain
Feature: Schema Declaration Domain Service
  Decides what a gateway statement that declares a schema, or ends its declaration, does in a client session.

  Background:
    Given a client session of role "teller" on reference "rewind-bank" of the gateway's database "postgresql"

  @id:scn~domain-schema-declaration-domain-service_declares-an-administered-schema-pass-through~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario: An Administered Schema Is Declared Pass-Through on the Session's Reference
    Given schema "accounts" exists, administered by the role, and is not declared
    When the session declares schema "accounts"
    Then schema "accounts" is declared "PASS_THROUGH" on reference "rewind-bank" by "teller"

  @id:scn~domain-schema-declaration-domain-service_creates-a-schema-that-does-not-exist-yet~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario: A Schema That Does Not Exist Yet Is Created First
    Given schema "reporting" does not exist
    When the session declares schema "reporting"
    Then schema "reporting" is created in the session, then declared "PASS_THROUGH" on reference "rewind-bank" by "teller"

  @id:scn~domain-schema-declaration-domain-service_refuses-a-declaration-inside-a-transaction~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario: A Declaration Inside a Transaction Is Refused
    Given schema "accounts" exists, administered by the role, and is not declared
    And the session is inside a transaction
    When the session declares schema "accounts"
    Then it is refused with SQLSTATE "25001" and error code "E-DDC-30"

  @id:scn~domain-schema-declaration-domain-service_refuses-another-reference-than-the-sessions~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario: A Declaration on Another Reference Than the Session's Is Refused
    Given schema "accounts" exists, administered by the role, and is not declared
    When the session declares schema "accounts" at reference "warehouse"
    Then it is refused with SQLSTATE "0A000" and error code "E-DDC-28"

  @id:scn~domain-schema-declaration-domain-service_refuses-another-database-than-the-gateways~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario: A Declaration for Another Database Than the Gateway's Is Refused
    Given schema "accounts" exists, administered by the role, and is not declared
    When the session declares schema "accounts" using database "oracle"
    Then it is refused with SQLSTATE "0A000" and error code "E-DDC-33"

  @id:scn~domain-schema-declaration-domain-service_refuses-a-second-declaration~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario: A Declared Schema Is Not Declared Again
    Given schema "accounts" exists, administered by the role, and is declared
    When the session declares schema "accounts"
    Then it is refused with SQLSTATE "42710" and error code "E-DDC-31"

  @id:scn~domain-schema-declaration-domain-service_refuses-a-role-that-does-not-administer-the-schema~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario: A Role That Does Not Administer an Existing Schema May Not Declare It
    Given schema "accounts" exists, not administered by the role, and is not declared
    When the session declares schema "accounts"
    Then it is refused with SQLSTATE "42501" and error code "E-DDC-29"

  @id:scn~domain-schema-declaration-domain-service_ends-a-declaration~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario: The Declaration of an Administered Schema Ends
    Given schema "accounts" exists, administered by the role, and is declared
    When the session ends the declaration of schema "accounts"
    Then the declaration of schema "accounts" ends, by "teller"

  @id:scn~domain-schema-declaration-domain-service_refuses-to-end-an-undeclared-schema~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario: The Declaration of an Undeclared Schema Does Not End
    Given schema "accounts" exists, administered by the role, and is not declared
    When the session ends the declaration of schema "accounts"
    Then it is refused with SQLSTATE "3F000" and error code "E-DDC-32"

  @id:scn~domain-schema-declaration-domain-service_refuses-to-end-inside-a-transaction~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario: Ending a Declaration Inside a Transaction Is Refused
    Given schema "accounts" exists, administered by the role, and is declared
    And the session is inside a transaction
    When the session ends the declaration of schema "accounts"
    Then it is refused with SQLSTATE "25001" and error code "E-DDC-30"

  @id:scn~domain-schema-declaration-domain-service_refuses-to-end-for-a-role-that-does-not-administer-the-schema~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario: A Role That Does Not Administer an Existing Schema May Not End Its Declaration
    Given schema "accounts" exists, not administered by the role, and is declared
    When the session ends the declaration of schema "accounts"
    Then it is refused with SQLSTATE "42501" and error code "E-DDC-29"

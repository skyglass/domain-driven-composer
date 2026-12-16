@domain
Feature: Schema Declaration Domain Service
  Decides what a removed declaration statement gets, and what a client sees of the declarations and registrations.

  Background:
    Given a client session of role "teller" on reference "rewind-bank"

  @id:scn~domain-schema-declaration-domain-service_refuses-a-removed-declaration-statement~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario Outline: A Removed Declaration Statement Is Refused, in a Transaction or Not
    Given the session <where>
    When the session sends the removed statement "<statement>"
    Then it is refused with SQLSTATE "0A000" and error code "E-SGC-118", whose mitigation says that a schema needs no declaration

    Examples:
      | statement             | where                      |
      | CREATE GATEWAY SCHEMA | is outside a transaction   |
      | DROP GATEWAY SCHEMA   | is inside a transaction    |

  @id:scn~domain-schema-declaration-domain-service_lists-the-sessions-reference-and-what-its-role-may-use~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario: The Listing Shows Only the Session's Reference, What Its Role May Use, and No Pass-Through Row
    Given these declarations and registrations:
      | schema    | mode         | reference   | declared by | the role may use it |
      | accounts  | BUFFERED     | rewind-bank | teller      | yes                 |
      | ledger    | REPLICABLE   | rewind-bank | teller      | yes                 |
      | vault     | BUFFERED     | rewind-bank | teller      | no                  |
      | warehouse | REPLICABLE   | reference   | teller      | yes                 |
      | savings   | PASS_THROUGH | rewind-bank | teller      | yes                 |
    When the session lists them
    Then it sees the schemas "accounts, ledger"

  @id:scn~domain-schema-declaration-domain-service_names-the-declarer-only-to-itself~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario: The Listing Names Who Declared a Schema Only to That Role
    Given these declarations and registrations:
      | schema   | mode       | reference   | declared by | the role may use it |
      | accounts | BUFFERED   | rewind-bank | teller      | yes                 |
      | ledger   | REPLICABLE | rewind-bank | dba         | yes                 |
    When the session lists them
    Then schema "accounts" is listed as declared by "teller", and schema "ledger" without its declarer

  @id:scn~domain-schema-declaration-domain-service_refuses-a-listing-inside-a-transaction~1
  # Covers: dom~schema-declaration-domain-service~1
  # Needs: at
  Scenario: A Listing Inside a Transaction Is Refused
    Given the session is inside a transaction
    When the session lists the declarations and registrations
    Then it is refused with SQLSTATE "25001" and error code "E-SGC-30"

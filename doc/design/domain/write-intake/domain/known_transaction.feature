@domain
Feature: Known Transaction
  A client sees a transaction by its ID in a schema its role may use, and by its key only when its role wrote it.

  @id:scn~domain-known-transaction_shows-a-transaction-by-its-id-to-any-role-that-may-use-the-schema~1
  # Covers: dom~known-transaction~1
  # Needs: at
  Scenario Outline: A Transaction ID Shows the Transaction to Any Role That May Use Its Schema
    Given the teller wrote the transaction "t-1" with the key "pay-1" into "transfers"
    When the role "<role>" that may use "<usable>" asks for "t-1"
    Then it sees the transaction: <sees>

    Examples:
      | role    | usable    | sees |
      | teller  | transfers | yes  |
      | auditor | transfers | yes  |
      | auditor | accounts  | no   |

  @id:scn~domain-known-transaction_shows-a-transaction-by-its-key-only-to-the-role-that-wrote-it~1
  # Covers: dom~known-transaction~1
  # Needs: at
  Scenario Outline: A Key Shows the Transaction Only to the Role That Wrote It
    Given the teller wrote the transaction "t-1" with the key "pay-1" into "transfers"
    When the role "<role>" that may use "transfers" asks for "pay-1"
    Then it sees the transaction: <sees>

    Examples:
      | role    | sees |
      | teller  | yes  |
      | auditor | no   |

  @id:scn~domain-known-transaction_shows-a-transaction-logged-without-its-role-only-by-its-id~1
  # Covers: dom~known-transaction~1
  # Needs: at
  Scenario: A Transaction Logged Before Roles Were Kept Shows Only by Its ID
    Given the transaction "t-1" with the key "pay-1" into "transfers" was logged without its role
    When the role "teller" that may use "transfers" asks for "pay-1"
    Then it sees the transaction: no

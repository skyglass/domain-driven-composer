@domain
Feature: Remembered Key
  An idempotency key belongs to the first transaction that carried it; only the same transaction sent again is a resend.

  @id:scn~domain-remembered-key_answers-the-same-transaction-as-a-resend~1
  # Covers: dom~remembered-key~1
  # Needs: at
  Scenario: The Same Transaction Sent Again Is a Resend
    Given the log remembers the key "pay-1" for the transaction "t-1" of the teller
    When the teller sends the same transaction with the key "pay-1"
    Then it is a resend of "t-1"

  @id:scn~domain-remembered-key_refuses-another-transaction~1
  # Covers: dom~remembered-key~1
  # Needs: at
  Scenario Outline: Another Transaction Under the Key Is Refused, and the Refusal Names Only the Key
    Given the log remembers the key "pay-1" for the transaction "t-1" of the teller
    When the transaction is sent again with <difference> and the key "pay-1"
    Then it is refused with SQLSTATE "22023" and error code "E-SGC-131", naming "pay-1" and not "t-1"
    
    Examples:
      | difference          |
      | another statement   |
      | another value       |
      | another search path |
      | another role        |

  @id:scn~domain-remembered-key_answers-a-key-remembered-without-a-digest-as-a-resend~1
  # Covers: dom~remembered-key~1
  # Needs: at
  Scenario: A Key Remembered Before Digests Were Kept Is a Resend
    Given the log remembers the key "pay-1" for the transaction "t-1" without a digest
    When the transaction is sent again with another value and the key "pay-1"
    Then it is a resend of "t-1"

  @id:scn~domain-remembered-key_keeps-the-key-for-the-first-transaction~1
  # Covers: dom~remembered-key~1
  # Needs: at
  Scenario: The First Transaction in the Instance Group's Order Keeps the Key
    Given two instances took two different transactions with the key "pay-1" at the same moment
    When the instance group commits them in its order
    Then the first is accepted and the second is refused with SQLSTATE "22023" and error code "E-SGC-131"

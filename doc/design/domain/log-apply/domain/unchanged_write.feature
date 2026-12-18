@domain
Feature: Unchanged Write
  Decides that an applied asynchronous transaction is a signal of a lost update, because a statement changed no row.

  @id:scn~domain-unchanged-write_names-the-statements-that-changed-no-row~1
  # Covers: dom~unchanged-write~1
  # Needs: at
  Scenario: A Transaction Whose Second Statement Changed No Row Is an Unchanged Write
    Given the asynchronous transaction "tx-7" with the idempotency key "pay-7" of schema "transfers" was applied
    When its statements changed 1 and 0 rows
    Then it is an unchanged write with warning code "W-SGC-132" naming "tx-7", "pay-7", "transfers", and the statement 2

  @id:scn~domain-unchanged-write_ignores-a-transaction-that-changed-rows~1
  # Covers: dom~unchanged-write~1
  # Needs: at
  Scenario: A Transaction Whose Every Statement Changed a Row Is No Unchanged Write
    Given the asynchronous transaction "tx-8" with the idempotency key "pay-8" of schema "transfers" was applied
    When its statements changed 1 and 3 rows
    Then it is no unchanged write

  @id:scn~domain-unchanged-write_ignores-a-dead-letter~1
  # Covers: dom~unchanged-write~1
  # Needs: at
  Scenario: A Dead Letter Is No Unchanged Write
    Given the asynchronous transaction "tx-9" with the idempotency key "pay-9" of schema "transfers" became a dead letter
    When none of its statements changed a row
    Then it is no unchanged write

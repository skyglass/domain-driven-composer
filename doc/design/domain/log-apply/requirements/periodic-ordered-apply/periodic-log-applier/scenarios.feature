@pending
Feature: periodic-log-applier
  The apply master, the leader of the global-log group, applies the log to
  each target in position order. Consecutive batchable INSERTs share one PostgreSQL transaction; every
  other log transaction is applied alone. The applied position is stored in
  the target in the same transaction, so every log transaction is applied
  exactly once.

  Background:
    Given target "primary" has applied position 10
    And the maximum batch size is 100

  @id:scn~log-apply.periodic-log-applier-applies-in-position-order~1
  # Covers: req~periodic-ordered-apply~1
  # Covers: uc~log-apply.periodic-log-applier~1
  Scenario: Apply log transactions in position order
    Given log positions 11 to 13 hold "INSERT INTO SALES.ORDERS VALUES (1, 100)", "UPDATE SALES.ORDERS SET TOTAL = TOTAL * 1.1", and "INSERT INTO SALES.ORDERS VALUES (2, 200)"
    When instance "api-1" runs the apply for target "primary"
    Then PostgreSQL executed log positions 11, 12, and 13 in that order
    And the ORDERS row with ID 1 has TOTAL 110 and the row with ID 2 has TOTAL 200
    And target "primary" has applied position 13

  @id:scn~log-apply.periodic-log-applier-batches-consecutive-inserts~1
  # Covers: req~periodic-ordered-apply~1
  # Covers: uc~log-apply.periodic-log-applier~1
  Scenario: Batch consecutive INSERTs and apply other transactions alone
    Given log positions 11 to 13 hold batchable INSERTs
    And log position 14 holds an ordered UPDATE
    And log position 15 holds a batchable INSERT
    When instance "api-1" runs the apply for target "primary"
    Then PostgreSQL committed 3 transactions for target "primary"
    And the first PostgreSQL transaction applied log positions 11 to 13 as one batch
    And the second PostgreSQL transaction applied only log position 14
    And the third PostgreSQL transaction applied only log position 15
    And each PostgreSQL transaction updated the applied position of target "primary"

  @id:scn~log-apply.periodic-log-applier-single-writer-per-target~1
  # Covers: req~periodic-ordered-apply~1
  # Covers: uc~log-apply.periodic-log-applier~1
  Scenario: Apply nothing unless the instance is the apply master
    Given log positions 11 to 13 hold batchable INSERTs
    And instance "api-1" is the apply master
    When instance "api-2" runs the apply for target "primary"
    Then instance "api-2" applied nothing to target "primary"

  @id:scn~log-apply.periodic-log-applier-retries-transient-failure~1
  # Covers: req~periodic-ordered-apply~1
  # Covers: uc~log-apply.periodic-log-applier~1
  Scenario: Retry a transient failure in the next period
    Given log positions 11 to 12 hold batchable INSERTs
    And the PostgreSQL connection fails transiently
    When instance "api-1" runs the apply for target "primary"
    Then target "primary" has applied position 10
    And target "primary" is "APPLYING"
    And the apply run is recorded with outcome "FAILED" and category "TRANSIENT"

  @id:scn~log-apply.periodic-log-applier-idle-when-caught-up~1
  # Covers: req~periodic-ordered-apply~1
  # Covers: uc~log-apply.periodic-log-applier~1
  Scenario: Do nothing when the target has applied the whole log
    Given the transaction log head is at position 10
    When instance "api-1" runs the apply for target "primary"
    Then no PostgreSQL transaction was started for target "primary"

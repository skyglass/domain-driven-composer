@pending
Feature: exactly-once-applier
  The apply master, the leader of the global-log group, applies the log to
  each target in position order. Consecutive batchable INSERTs share one PostgreSQL transaction; every
  other log transaction is applied alone. The applied position is stored in
  the target in the same transaction, so every log transaction is applied
  exactly once.

  Background:
    Given target "primary" has applied position 10
    And the maximum batch size is 100

  @id:scn~log-apply.exactly-once-applier-rolls-back-position-with-failed-commit~1
  # Covers: req~apply-each-transaction-exactly-once~1
  # Covers: uc~log-apply.exactly-once-applier~1
  Scenario: Keep the applied position when the PostgreSQL commit fails
    Given log position 11 holds "INSERT INTO SALES.ORDERS VALUES (1, 100)"
    And the PostgreSQL commit fails transiently once
    When instance "api-1" runs the apply for target "primary" twice
    Then target "primary" has applied position 11
    And SALES.ORDERS contains the row with ID 1 exactly once

  @id:scn~log-apply.exactly-once-applier-takes-over-after-instance-stop~1
  # Covers: req~apply-each-transaction-exactly-once~1
  # Covers: uc~log-apply.exactly-once-applier~1
  Scenario: Take over a target after the applying instance stopped
    Given log positions 11 to 15 hold batchable INSERTs
    And instance "api-1" is the apply master
    And instance "api-1" stopped after PostgreSQL committed log positions 11 to 13 but before it recorded the run
    And instance "api-2" was elected leader of the global-log group
    When instance "api-2" runs the apply for target "primary"
    Then PostgreSQL executed log positions 14 and 15 only
    And each of log positions 11 to 15 was applied exactly once
    And target "primary" has applied position 15

  @id:scn~log-apply.exactly-once-applier-fences-former-apply-master~1
  # Covers: req~apply-each-transaction-exactly-once~1
  # Covers: uc~log-apply.exactly-once-applier~1
  Scenario: Roll back an apply by a former apply master
    Given log position 11 holds a batchable INSERT
    And instance "api-2" was elected leader of the global-log group and applied log position 11
    When instance "api-1", still assuming it is the apply master, applies log position 11
    Then the PostgreSQL transaction of instance "api-1" is rolled back
    And log position 11 was applied exactly once

  @id:scn~log-apply.exactly-once-applier-records-a-run-after-a-crash~1
  # Covers: req~apply-each-transaction-exactly-once~1
  # Covers: uc~log-apply.exactly-once-applier~1
  Scenario: Record a run for work that was applied before a crash
    Given target "primary" has applied position 15
    And the last apply run of target "primary" ends at log position 10
    When instance "api-2" runs the apply for target "primary"
    Then an apply run with outcome "RECOVERED" covers log positions 11 to 15
    And no log position is executed again

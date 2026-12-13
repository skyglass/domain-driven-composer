@pending
Feature: skipped-entry-applier
  The apply master, the leader of the global-log group, applies the log to
  each target in position order. Consecutive batchable INSERTs share one PostgreSQL transaction; every
  other log transaction is applied alone. The applied position is stored in
  the target in the same transaction, so every log transaction is applied
  exactly once.

  Background:
    Given target "primary" has applied position 10
    And the maximum batch size is 100

  @id:scn~log-apply.skipped-entry-applier-halts-on-rejected-transaction~2
  # Covers: req~skip-failed-log-entry~2
  # Covers: uc~log-apply.skipped-entry-applier~1
  Scenario: Halt the reference on a schema error
    Given target "primary" is the reference database
    And log position 11 holds a batchable INSERT
    And log position 12 holds "UPDATE SALES.MISSING SET X = ?" with parameter VARCHAR "secret value"
    And log position 13 holds a batchable INSERT
    And PostgreSQL rejects log position 12 with error code "42000" because the object does not exist
    When instance "api-1" runs the apply for target "primary"
    Then target "primary" has applied position 11
    And target "primary" is "HALTED" at log position 12 with category "SCHEMA" and error code "42000"
    And log position 12 is not in the dead-letter queue
    And log position 13 was not applied
    And the recorded failure reason contains neither "SALES.MISSING" nor "secret value"

  @id:scn~log-apply.skipped-entry-applier-isolates-failure-in-batch~2
  # Covers: req~skip-failed-log-entry~2
  # Covers: uc~log-apply.skipped-entry-applier~1
  Scenario: Find the failing log transaction inside a batch of a table that halts
    Given the data error policy of table SALES.ORDERS is "HALT"
    And log positions 11 to 13 hold batchable INSERTs into SALES.ORDERS
    And PostgreSQL rejects log position 12 with error code "22002"
    When instance "api-1" runs the apply for target "primary"
    Then target "primary" has applied position 11
    And target "primary" is "HALTED" at log position 12 with category "DATA"

  @id:scn~log-apply.skipped-entry-applier-applies-past-skipped-transaction~1
  # Covers: req~skip-failed-log-entry~2
  # Covers: uc~log-apply.skipped-entry-applier~1
  Scenario: Apply past a skipped log transaction
    Given log positions 11 to 13 hold batchable INSERTs
    And log position 14 records that administrator "ada" skipped the log transaction at position 12
    And target "primary" is "HALTED" at log position 12
    When instance "api-1" runs the apply for target "primary"
    Then PostgreSQL executed log positions 11 and 13 only
    And target "primary" is "APPLYING" with applied position 14

@pending
Feature: data-error-policy-applier
  The apply master, the leader of the global-log group, applies the log to
  each target in position order. Consecutive batchable INSERTs share one PostgreSQL transaction; every
  other log transaction is applied alone. The applied position is stored in
  the target in the same transaction, so every log transaction is applied
  exactly once.

  Background:
    Given target "primary" has applied position 10
    And the maximum batch size is 100

  @id:scn~log-apply.data-error-policy-applier-dead-letters-data-error-globally~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-apply.data-error-policy-applier~1
  Scenario: Dead-letter a data error on the reference for every target
    Given target "primary" is the reference database and target "dr" subscribes to it
    And log positions 11 to 13 hold batchable INSERTs into SALES.ORDERS with the default policy
    And PostgreSQL rejects log position 12 on "primary" with a duplicate key error
    When the apply runs for both targets until they are caught up
    Then log position 12 is in the dead-letter queue with scope "GLOBAL"
    And log positions 11 and 13 are applied on "primary" and on "dr"
    And log position 12 was never sent to "dr"

  @id:scn~log-apply.data-error-policy-applier-blocks-tables-on-a-subscriber-only-failure~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-apply.data-error-policy-applier~1
  Scenario: Block the tables of a transaction that fails only on a subscriber
    Given target "primary" is the reference database and target "dr" subscribes to it
    And log position 12 holds "INSERT INTO SALES.ORDERS (ID) VALUES (5)"
    And target "dr" already has a row with ID 5 in SALES.ORDERS
    When the apply runs for both targets until they are caught up
    Then log position 12 is applied on "primary"
    And target "dr" rolls back log position 12 and blocks table SALES.ORDERS as "DIVERGED"
    And log position 12 is no dead letter, and a repair of SALES.ORDERS on "dr" from the reference starts

  @id:scn~log-apply.data-error-policy-applier-keeps-subscribers-behind-reference~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-apply.data-error-policy-applier~1
  Scenario: Never apply to a subscriber beyond the reference
    Given target "primary" is the reference database and target "dr" subscribes to it
    And target "primary" has applied position 20 and is "HALTED"
    When the apply runs for target "dr"
    Then target "dr" has applied position 20 at most

  @id:scn~log-apply.data-error-policy-applier-pauses-subscriber-on-schema-error~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-apply.data-error-policy-applier~1
  Scenario: Pause a subscriber on a schema error instead of dead-lettering
    Given target "primary" is the reference database and target "dr" subscribes to it
    And table SALES.ORDERS on "dr" lacks column NOTE
    And log position 12 holds "INSERT INTO SALES.ORDERS (ID, NOTE) VALUES (7, 'x')"
    When the apply runs for both targets until they are caught up
    Then log position 12 is applied on "primary"
    And target "dr" is "SCHEMA_ERROR" at log position 12
    And log position 12 is not in the dead-letter queue

  @id:scn~log-apply.data-error-policy-applier-halts-after-repeated-timeouts~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-apply.data-error-policy-applier~1
  Scenario: Halt instead of dead-lettering after repeated timeouts
    Given log position 12 holds an UPDATE that runs longer than the apply timeout
    When the apply for target "primary" times out as often as the retry limit allows
    Then target "primary" is "HALTED" at log position 12 with category "TIMEOUT"
    And log position 12 is not in the dead-letter queue

  @id:scn~log-apply.data-error-policy-applier-parks-transactions-behind-dead-letter~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-apply.data-error-policy-applier~1
  Scenario: Park later transactions on the same partition value behind a dead letter
    Given the partition column of SALES.ORDERS is ID
    And log position 12 holds "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (5, 'new')"
    And log position 13 holds "UPDATE SALES.ORDERS SET STATUS = 'paid' WHERE ID = 5"
    And log position 14 holds "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (6, 'new')"
    And PostgreSQL rejects log position 12 on "primary" with a data error
    When the apply runs for target "primary"
    Then log position 12 is in the dead-letter queue
    And log position 13 is "PARKED" behind log position 12
    And log position 14 is applied
    When an administrator retries the dead letter of log position 12 after fixing its cause
    Then log positions 12 and 13 are applied in this order

  @id:scn~log-apply.data-error-policy-applier-halts-on-unknown-error~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-apply.data-error-policy-applier~1
  Scenario: Halt on an error code that is not in the mapping
    Given log position 12 holds a batchable INSERT
    And PostgreSQL rejects log position 12 with an error code that is not in the mapping
    When instance "api-1" runs the apply for target "primary"
    Then target "primary" is "HALTED" at log position 12 with category "UNKNOWN"
    And log position 12 is not in the dead-letter queue

  @id:scn~log-apply.data-error-policy-applier-stops-fenced-writer~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-apply.data-error-policy-applier~1
  Scenario: Stop a former leader whose fencing token is outdated
    Given instance "api-1" was paused and a newer leader has applied to target "primary" in a later term
    When instance "api-1" resumes and tries to apply log position 12
    Then the write is rejected as "FENCED"
    And instance "api-1" stops applying without a retry or a dead letter

  @id:scn~log-apply.data-error-policy-applier-blocks-tables-on-a-row-count-mismatch~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-apply.data-error-policy-applier~1
  Scenario: Roll back and block a subscriber whose result differs from the reference's
    Given target "primary" is the reference database and target "dr" subscribes to it
    And log position 12 holds "UPDATE SALES.ORDERS SET STATUS = 'closed' WHERE REGION = 'EU'"
    And the update changes 120 rows on "primary" and 119 rows on "dr"
    When the apply runs for both targets until they are caught up
    Then target "dr" rolls back log position 12 before it commits
    And table SALES.ORDERS on "dr" is blocked as "DIVERGED" until it is repaired from the reference

  @id:scn~log-apply.data-error-policy-applier-waits-behind-a-blocked-table~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-apply.data-error-policy-applier~1
  Scenario: Hold a later transaction that touches a blocked table
    Given table SALES.ORDERS on target "dr" is blocked
    And log position 13 updates SALES.CUSTOMERS from a query on SALES.ORDERS, and log position 14 writes only SALES.ITEMS
    When the apply runs for "dr"
    Then log position 13 waits as a whole, and SALES.CUSTOMERS joins the blocked tables
    And log position 14 is applied

  @id:scn~log-apply.data-error-policy-applier-applies-the-rest-of-a-failed-batch-again~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-apply.data-error-policy-applier~1
  Scenario: Roll back a failed batch and apply it again without the excluded transaction
    Given target "primary" is the reference database
    And log positions 11 to 13 form one batch, and PostgreSQL rejects log position 12 with a duplicate key error
    When the apply runs for "primary"
    Then the whole batch is rolled back with the applied position at 10
    And the log records the exclusion of log position 12
    And log positions 11 and 13 are applied again in order, and the applied position is 13

  @id:scn~log-apply.data-error-policy-applier-refuses-a-version-conflict-without-a-dead-letter~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-apply.data-error-policy-applier~1
  Scenario: Refuse a versioned write whose versions differ, without a dead letter
    Given target "primary" is the reference database
    And log position 12 is a versioned write whose stated version of SALES.ORDERS row 7 is older than the reference's
    When the apply runs for "primary"
    Then log position 12 is refused with the reason "VERSION_CONFLICT" for every target
    And it is no dead letter, and the producer learns the refusal

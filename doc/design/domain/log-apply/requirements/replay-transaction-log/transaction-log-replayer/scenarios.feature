@pending
Feature: transaction-log-replayer
  An administrator registers another PostgreSQL database as a replay target with
  a baseline position. The target is then applied through the same apply master,
  ordering, and position tracking as every other target, and reaches the same
  table contents.

  Background:
    Given the log holds positions 1 to 20 with batchable INSERTs, an UPDATE using current values, a DELETE, a MERGE, and a multi-statement transaction
    And log position 21 records that administrator "ada" skipped the log transaction at position 12
    And target "primary" started from an empty schema "SALES" and has applied position 21

  @id:scn~log-apply.transaction-log-replayer-reaches-same-state~1
  # Covers: req~replay-transaction-log~3
  # Covers: uc~log-apply.transaction-log-replayer~1
  Scenario: Replay the log onto an empty database
    Given administrator "ada" is authenticated with role SGC_GATEWAY_OPERATOR
    And PostgreSQL database "dr" contains an empty schema "SALES"
    When the administrator registers database "dr" as replay target "dr" with baseline position 0
    And the apply runs for target "dr" until it is caught up
    Then the registration response status is 201
    And target "dr" has applied position 21
    And every table in schema "SALES" has the same ordered row checksum on "primary" and "dr"

  @id:scn~log-apply.transaction-log-replayer-repeats-skips~1
  # Covers: req~replay-transaction-log~3
  # Covers: uc~log-apply.transaction-log-replayer~1
  Scenario: Repeat a recorded skip during replay
    Given replay target "dr" is registered with baseline position 0
    When the apply runs for target "dr" until it is caught up
    Then log position 12 was not executed on "dr"
    And target "dr" is "APPLYING"

  @id:scn~log-apply.transaction-log-replayer-resumes-interrupted-replay~1
  # Covers: req~replay-transaction-log~3
  # Covers: uc~log-apply.transaction-log-replayer~1
  Scenario: Resume an interrupted replay
    Given replay target "dr" is registered with baseline position 0
    And the replay of target "dr" was interrupted after applied position 8
    When the apply runs for target "dr" until it is caught up
    Then each of log positions 9 to 21 was applied to "dr" exactly once
    And every table in schema "SALES" has the same ordered row checksum on "primary" and "dr"

  @id:scn~log-apply.transaction-log-replayer-starts-after-baseline~1
  # Covers: req~replay-transaction-log~3
  # Covers: uc~log-apply.transaction-log-replayer~1
  Scenario: Start a replay after the baseline position of a restored backup
    Given administrator "ada" is authenticated with role SGC_GATEWAY_OPERATOR
    And PostgreSQL database "dr" was restored from a backup of "primary" taken at applied position 15
    When the administrator registers database "dr" as replay target "dr" with baseline position 15
    And the apply runs for target "dr" until it is caught up
    Then PostgreSQL executed log positions 16 to 21 only on "dr"
    And every table in schema "SALES" has the same ordered row checksum on "primary" and "dr"

  @id:scn~log-apply.transaction-log-replayer-rejects-baseline-beyond-head~1
  # Covers: req~replay-transaction-log~3
  # Covers: uc~log-apply.transaction-log-replayer~1
  Scenario: Reject a baseline position beyond the log head
    Given administrator "ada" is authenticated with role SGC_GATEWAY_OPERATOR
    When the administrator registers database "dr" as replay target "dr" with baseline position 99
    Then the registration response status is 422
    And no target "dr" exists

  @id:scn~log-apply.transaction-log-replayer-keeps-fixed-values~1
  # Covers: req~replay-transaction-log~3
  # Covers: uc~log-apply.transaction-log-replayer~1
  Scenario: Replay a statement with pinned and generated values
    Given log position 22 holds an UPDATE with a pinned CURRENT_TIMESTAMP and log position 23 an INSERT with a generated SYS_GUID
    And replay target "dr" is registered with baseline position 0
    When the apply runs for target "dr" until it is caught up
    Then every table in schema "SALES" has the same ordered row checksum on "primary" and "dr"

  @id:scn~log-apply.transaction-log-replayer-shows-accepted-differences~1
  # Covers: req~replay-transaction-log~3
  # Covers: uc~log-apply.transaction-log-replayer~1
  Scenario: Show the documented difference of a table that accepts differences
    Given log position 22 holds an UPDATE of SALES.EVENTS marked with the non-deterministic function RANDOM
    And replay target "dr" is registered with baseline position 0
    When the apply runs for target "dr" until it is caught up
    Then every table in schema "SALES" other than EVENTS has the same ordered row checksum on "primary" and "dr"
    And the log status counts 1 non-deterministic transaction for SALES.EVENTS

  @id:scn~log-apply.transaction-log-replayer-applies-rows-as-stored~1
  # Covers: req~replay-transaction-log~3
  # Covers: uc~log-apply.transaction-log-replayer~1
  Scenario: Apply a statement stored as rows without evaluating it again
    Given log position 22 holds a statement in the format "ROW" with the rows the reference changed
    When target "replay" applies the log from its baseline
    Then it writes exactly those rows, without running the statement that produced them

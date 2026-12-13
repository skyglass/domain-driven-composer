@pending
Feature: session-value-applier
  The apply master, the leader of the global-log group, applies the log to
  each target in position order. Consecutive batchable INSERTs share one PostgreSQL transaction; every
  other log transaction is applied alone. The applied position is stored in
  the target in the same transaction, so every log transaction is applied
  exactly once. Every transaction runs with the declared session parameters of its entry.

  Background:
    Given target "primary" has applied position 10
    And the maximum batch size is 100
    And the declared session parameters set NLS_DATE_FORMAT to 'YYYY-MM-DD' and TIME_ZONE to 'UTC'

  @pending
  @id:scn~log-apply.session-value-applier-applies-with-the-declared-session-values~1
  # Covers: req~same-session-values-everywhere~2
  # Covers: uc~log-apply.session-value-applier~1
  Scenario: Apply with the declared session values on a target whose defaults differ
    Given target "primary" is the reference database and target "dr" subscribes to it
    And target "dr" has the system value NLS_DATE_FORMAT 'MM/DD/YYYY'
    And log position 11 holds "INSERT INTO SALES.ORDERS (ID, ORDERED) VALUES (1, '2024-02-01')"
    When the apply runs for both targets until they are caught up
    Then SALES.ORDERS holds ORDERED 2024-02-01 for ID 1 on "primary" and on "dr"
    And the difference of target "dr" is reported, naming NLS_DATE_FORMAT, 'MM/DD/YYYY', and 'YYYY-MM-DD'

  @pending
  @id:scn~log-apply.session-value-applier-replays-with-the-declared-session-values~1
  # Covers: req~same-session-values-everywhere~2
  # Covers: uc~log-apply.session-value-applier~1
  Scenario: Replay with the declared session values of the entry's declaration
    Given log position 11 holds a transaction logged with the declaration that sets TIME_ZONE to 'UTC'
    And the reference's system TIME_ZONE was changed to 'EUROPE/BERLIN' afterwards
    When log position 11 is replayed onto a new database
    Then the replay runs log position 11 with TIME_ZONE 'UTC'

  @pending
  @id:scn~log-apply.session-value-applier-pauses-target-with-a-system-only-mismatch~2
  # Covers: req~same-session-values-everywhere~2
  # Covers: uc~log-apply.session-value-applier~1
  Scenario: Pause a target whose system-only value differs from the declaration
    Given target "dr" subscribes to the reference
    And the declared session parameters set SQL_IDENTIFIER_COMPARISON to 'CASE SENSITIVE'
    And target "dr" has SQL_IDENTIFIER_COMPARISON 'CASE INSENSITIVE'
    When the apply runs for target "dr"
    Then target "dr" is paused with reason "SESSION_SETTINGS_MISMATCH" naming SQL_IDENTIFIER_COMPARISON and both values

@pending
Feature: ddl-applier
  The apply master, the leader of the global-log group, applies the log to
  each target in position order. Consecutive batchable INSERTs share one PostgreSQL transaction; every
  other log transaction is applied alone. The applied position is stored in
  the target in the same transaction, so every log transaction is applied
  exactly once.

  Background:
    Given target "primary" has applied position 10
    And the maximum batch size is 100

  @id:scn~log-apply.ddl-applier-runs-flyway-scripts-at-marker~1
  # Covers: req~safe-ddl~5
  # Covers: uc~log-apply.ddl-applier~1
  Scenario: Run the same Flyway scripts at a schema change marker
    Given a subscriber has applied up to a schema change marker with a new release
    When the subscriber's apply reaches the marker
    Then it runs the scripts of that release before any later transaction
    And its Flyway history has the same versions and checksums as the marker

  @id:scn~log-apply.ddl-applier-pauses-subscriber-on-failed-migration~1
  # Covers: req~safe-ddl~5
  # Covers: uc~log-apply.ddl-applier~1
  Scenario: Pause only the subscriber whose Flyway script fails
    Given a subscriber where a script of the marker's release fails
    When the subscriber's apply reaches the marker
    Then that subscription is paused with the reason "MIGRATION_FAILED" and an alert
    And the reference and the other subscribers continue

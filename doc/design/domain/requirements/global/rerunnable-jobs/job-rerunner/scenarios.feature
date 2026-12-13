@pending
Feature: rerunnable-jobs
  Rerunnable jobs: the minimal scenarios of this crosscutting requirement, which
  cover the requirement and no use case.

  @id:scn~log-operations.check-table-through-the-log-runs-a-job-on-demand~1
  # Covers: req~rerunnable-jobs~1
  # Covers: uc~operations.job-rerunner~1
  Scenario: Run a configured job on demand
    Given an administrator configured a table check job with a daily schedule
    When an operator runs the job
    Then the answer is an operation for one execution with a snapshot of the job configuration

  @id:scn~log-operations.check-table-through-the-log-runs-each-slot-once~1
  # Covers: req~rerunnable-jobs~1
  # Covers: uc~operations.job-rerunner~1
  Scenario: Run a scheduled slot exactly once across a failover
    Given the table check job is scheduled for 02:00
    When the instance running it fails at 02:00 and another instance takes over
    Then exactly one execution exists for the 02:00 slot

  @id:scn~log-operations.check-table-through-the-log-skips-a-slot-during-a-run~1
  # Covers: req~rerunnable-jobs~1
  # Covers: uc~operations.job-rerunner~1
  Scenario: Record a slot that falls in a running execution as skipped
    Given an execution of the table check job is still running when its next slot is due
    Then the slot is recorded as skipped
    And at most one catch-up execution runs after the running one has finished

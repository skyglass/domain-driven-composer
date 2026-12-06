@pending
Feature: deadline-scheduler
  An aggregate or a process manager must be able to schedule a deadline that is recorded as an event, survives the loss of any node, fires once as a call of its deadline handler on the actor that owns the aggregate, and can be cancelled; scheduled, fired, and cancelled deadlines must be readable as of any time.

  @id:scn~composition.deadline-scheduler-fires-a-deadline-once-after-a-node-restart~1
  # Covers: req~schedule-durable-deadlines~1
  # Covers: uc~composition.deadline-scheduler~1
  Scenario: Fire a deadline once after a node restart
    Given account "acc-42" scheduled deadline "month-end-interest" for the 1st at 00:00
    When the node that owns "acc-42" restarts at 23:59 on the last day
    Then the deadline fires once on the new owner, and "InterestCredited" is stored once

  @id:scn~composition.deadline-scheduler-cancels-a-deadline~1
  # Covers: req~schedule-durable-deadlines~1
  # Covers: uc~composition.deadline-scheduler~1
  Scenario: Cancel a deadline
    Given transfer "t-1" scheduled deadline "transfer-timeout" for 10 minutes
    When the transfer completes before it
    Then the deadline is cancelled and never fires

  @id:scn~composition.deadline-scheduler-shows-deadlines-as-of-a-time~1
  # Covers: req~schedule-durable-deadlines~1
  # Covers: uc~composition.deadline-scheduler~1
  Scenario: Show deadlines as of a time
    When the analyst reads the deadlines of "acc-42" as of the last day at 12:00
    Then "month-end-interest" is scheduled for the 1st at 00:00

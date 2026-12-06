@pending
Feature: event-accountant
  For every consumer group, every event up to the visibility horizon must be accounted for as handled, skipped by a recorded decision, or waiting in a dead-letter channel; lag, dead letters, and unaccounted events must be visible as metrics and in health, and a group must keep processing when nodes fail, because standby nodes take over expired claims.

  @id:scn~composition.event-accountant-accounts-for-every-event-after-a-failure-storm~1
  # Covers: req~account-for-every-event-of-every-consumer-group~1
  # Covers: uc~composition.event-accountant~1
  Scenario: Account for every event after a failure storm
    Given 10,000 events, handlers that fail at random, and a node killed during processing
    When the reconciliation of group "statements" runs
    Then every event is handled, skipped with a reason, or in "statements.dead", and none is unaccounted

  @id:scn~composition.event-accountant-reports-lag-and-dead-letters-in-health~1
  # Covers: req~account-for-every-event-of-every-consumer-group~1
  # Covers: uc~composition.event-accountant~1
  Scenario: Report lag and dead letters in health
    Given group "notifications" has a lag of 120 events and 2 dead letters
    When the administrator reads health
    Then both numbers are shown per group, and readiness degrades with an error code when the lag passes its configured limit

  @id:scn~composition.event-accountant-takes-over-the-segments-of-a-failed-node~1
  # Covers: req~account-for-every-event-of-every-consumer-group~1
  # Covers: uc~composition.event-accountant~1
  Scenario: Take over the segments of a failed node
    Given 3 nodes claim the segments of "statements" and a fourth node is on standby
    When one claiming node stops
    Then the standby node takes its segments after the claim timeout and continues after the last processed mark

@pending
Feature: state-rebuilder
  Every save must be one event-sourcing transaction of SQL: its events are appended to the time-series event table, which is append-only and immutable, and the state table is only the current state derived from them, in the same transaction; the state of any aggregate, now or as of any past time, must be rebuildable by replaying its events, and a rebuild must give the same state as the stored one.

  @id:scn~composition.state-rebuilder-rebuilds-the-state-by-replaying-the-events~1
  # Covers: req~keep-events-as-the-only-source-of-truth~1
  # Covers: uc~composition.state-rebuilder~1
  Scenario: Rebuild the state by replaying the events
    Given several accounts were opened, credited, and frozen
    When the state of aggregate "account" is rebuilt by replaying every event from the start
    Then the rebuilt state is the same as the stored state

  @id:scn~composition.state-rebuilder-goes-back-in-time-by-replaying-up-to-a-time~1
  # Covers: req~keep-events-as-the-only-source-of-truth~1
  # Covers: uc~composition.state-rebuilder~1
  Scenario: Go back in time by replaying the events up to a time
    Given account "acc-42" was opened at 10:00, credited with interest at 10:20, and frozen at 11:00
    When the state of account "acc-42" is replayed up to 10:30
    Then it has the interest and status "OPEN", the same as the state valid at 10:30

  @id:scn~composition.state-rebuilder-finds-a-state-that-differs-from-its-events~1
  # Covers: req~keep-events-as-the-only-source-of-truth~1
  # Covers: uc~composition.state-rebuilder~1
  Scenario: Find a state that differs from its events
    Given the state row of account "acc-42" was changed outside the generated repository
    When the state of aggregate "account" is verified against its events
    Then the verification names account "acc-42" and its differing fields, and a rebuild repairs it

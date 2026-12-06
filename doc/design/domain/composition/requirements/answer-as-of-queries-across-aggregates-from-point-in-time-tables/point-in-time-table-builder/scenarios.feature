@pending
Feature: point-in-time-table-builder
  The state of every aggregate of a type at the declared points in time (for example the end of each day) must be readable from a point-in-time table with one row per aggregate and point, derived from the events and rebuildable, so that a question about many aggregates at a time needs no scan of every validity period.

  @id:scn~composition.point-in-time-table-builder-reads-every-balance-at-the-end-of-a-day~1
  # Covers: req~answer-as-of-queries-across-aggregates-from-point-in-time-tables~1
  # Covers: uc~composition.point-in-time-table-builder~1
  Scenario: Read every balance at the end of a day
    Given aggregate "account" declares a daily point in time
    When the analyst reads every balance at the end of 2026-12-05 from "account_pit"
    Then the result equals the same question answered from the validity periods of "account_state"

  @id:scn~composition.point-in-time-table-builder-rebuilds-a-point-in-time-table-from-the-events~1
  # Covers: req~answer-as-of-queries-across-aggregates-from-point-in-time-tables~1
  # Covers: uc~composition.point-in-time-table-builder~1
  Scenario: Rebuild a point-in-time table from the events
    Given "account_pit" holds the points of the last month
    When it is rebuilt by replaying the events
    Then it is the same as before

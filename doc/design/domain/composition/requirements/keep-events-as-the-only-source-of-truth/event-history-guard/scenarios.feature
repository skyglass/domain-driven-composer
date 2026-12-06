@pending
Feature: event-history-guard
  Every save must be one event-sourcing transaction of SQL: its events are appended to the time-series event table, which is append-only and immutable, and the state table is only the current state derived from them, in the same transaction; the state of any aggregate, now or as of any past time, must be rebuildable by replaying its events, and a rebuild must give the same state as the stored one.

  @id:scn~composition.event-history-guard-refuses-to-change-a-stored-event~1
  # Covers: req~keep-events-as-the-only-source-of-truth~1
  # Covers: uc~composition.event-history-guard~1
  Scenario: Refuse to change or delete a stored event
    Given stream "acc-42" holds "AccountOpened" at version 1
    When a client runs "UPDATE account_event SET payload = '{}'" or "DELETE FROM account_event" through the gateway
    Then the statement is refused, and the event is unchanged

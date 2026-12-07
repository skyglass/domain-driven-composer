@pending
Feature: event-processor-replayer
  An event processor of a client application must receive the events it handles in global order and keep its position; resetting it must call its reset handler and replay every event from the start or up to a time, so that a projection of the application can be rebuilt and taken back in time.

  @id:scn~composition.event-processor-replayer-handles-events-in-global-order~1
  # Covers: req~replay-events-into-event-handlers~1
  # Covers: uc~composition.event-processor-replayer~1
  Scenario: Handle events in global order
    Given the processor "account-summary" handles "AccountOpened" and "AccountFrozen"
    When accounts "acc-42" and "acc-43" are opened and "acc-42" is frozen
    Then "account-summary" handled the three events in the order they were recorded

  @id:scn~composition.event-processor-replayer-replays-from-the-start-after-a-reset~1
  # Covers: req~replay-events-into-event-handlers~1
  # Covers: uc~composition.event-processor-replayer~1
  Scenario: Replay from the start after a reset
    Given "account-summary" has handled every event
    When the client application resets "account-summary"
    Then its reset handler runs once and it handles every event again, in the same order

  @id:scn~composition.event-processor-replayer-replays-up-to-a-time~1
  # Covers: req~replay-events-into-event-handlers~1
  # Covers: uc~composition.event-processor-replayer~1
  Scenario: Replay up to a time
    Given account "acc-42" was opened at 10:00 and frozen at 11:00
    When the client application replays "account-summary" up to 10:30
    Then the summary shows account "acc-42" as placed

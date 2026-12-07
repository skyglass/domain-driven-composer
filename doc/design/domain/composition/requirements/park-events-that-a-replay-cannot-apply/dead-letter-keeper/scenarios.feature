@pending
Feature: dead-letter-keeper
  When a replay after a correction finds a later event that now breaks a rule of its aggregate, the composer must park that event and every later event of the stream as dead letters, with the rule's error code, keep the state at the last event that still applies, mark the aggregate as waiting for a decision, and replay the parked events through the same handlers when a person retries or discards them; a dead letter is itself an event-sourced aggregate that can be read as of any time.

  @id:scn~composition.dead-letter-keeper-parks-the-events-a-correction-breaks~1
  # Covers: req~park-events-that-a-replay-cannot-apply~1
  # Covers: uc~composition.dead-letter-keeper~1
  Scenario: Park the events a correction breaks
    Given account "acc-42" received a deposit recorded as 1000 instead of 100, then a withdrawal of 500
    When the deposit is corrected to 100
    Then the withdrawal is parked as a dead letter with the rule's error code, and "acc-42" waits for a decision at a balance of 100

  @id:scn~composition.dead-letter-keeper-replays-parked-events-on-retry~1
  # Covers: req~park-events-that-a-replay-cannot-apply~1
  # Covers: uc~composition.dead-letter-keeper~1
  Scenario: Replay parked events on retry
    Given the parked withdrawal above and an approved overdraft
    When the administrator retries the dead letter
    Then the withdrawal is replayed through the same handler and the dead letter has events "DeadLetterParked" and "DeadLetterRetried"

  @id:scn~composition.dead-letter-keeper-records-a-discard-as-an-event~1
  # Covers: req~park-events-that-a-replay-cannot-apply~1
  # Covers: uc~composition.dead-letter-keeper~1
  Scenario: Record a discard as an event
    When the administrator discards the parked withdrawal with a compensating command
    Then "DeadLetterDiscarded" and the compensating event are stored, and the later parked events are replayed

  @id:scn~composition.dead-letter-keeper-shows-a-dead-letter-as-of-a-time~1
  # Covers: req~park-events-that-a-replay-cannot-apply~1
  # Covers: uc~composition.dead-letter-keeper~1
  Scenario: Show a dead letter as of a time
    Given a dead letter parked at 12:00 and retried at 14:00
    When the analyst reads it as of 13:00
    Then it is parked, with its reason and the events that were waiting

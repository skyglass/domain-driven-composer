@pending
Feature: channel-event-publisher
  Every event must reach each channel its annotation names, in stream order, at least once, from an outbox written in the same transaction as the event; a channel consumer confirms the last position it has processed and receives nothing twice after that.

  @id:scn~composition.channel-event-publisher-delivers-an-event-to-its-channel~1
  # Covers: req~deliver-events-to-their-channels~1
  # Covers: uc~composition.channel-event-publisher~1
  Scenario: Deliver an event to its channel
    Given event "AccountOpened" is delivered to channel "ledger"
    When the client application places account "acc-42"
    Then the consumer of channel "ledger" receives "AccountOpened" of account "acc-42"

  @id:scn~composition.channel-event-publisher-resumes-a-consumer-after-its-confirmed-position~1
  # Covers: req~deliver-events-to-their-channels~1
  # Covers: uc~composition.channel-event-publisher~1
  Scenario: Resume a consumer after its confirmed position
    Given the consumer of channel "ledger" confirmed position 7
    When the consumer reconnects
    Then it receives the events after position 7 in order

  @id:scn~composition.channel-event-publisher-writes-no-outbox-row-for-an-event-without-channel~1
  # Covers: req~deliver-events-to-their-channels~1
  # Covers: uc~composition.channel-event-publisher~1
  Scenario: Write no outbox row for an event without channel
    Given event "AccountNoteAdded" names no channel
    When the client application adds a note to account "acc-42"
    Then no outbox row is written for it

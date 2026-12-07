@pending
Feature: event-corrector
  A wrong event must be correctable without changing history: a correction event names the wrong event and its right content, the state is rebuilt by rewinding to the wrong event and replaying every later event with the correction, and both the wrong event and the correction stay readable with SQL.

  @id:scn~composition.event-corrector-corrects-an-event-and-replays-the-later-ones~1
  # Covers: req~correct-an-event-by-rewinding-and-replaying~1
  # Covers: uc~composition.event-corrector~1
  Scenario: Correct an event and replay the later ones
    Given account "acc-42" received deposit "d-1" of 100 that should have been 1000
    And then transferred 50 to account "acc-7", and then was credited 10 percent interest
    When the client application corrects deposit "d-1" to 1000
    Then every later event is replayed and the balance of "acc-42" is 1045 instead of 55
    And the event table still holds the wrong deposit and the correction that names it

  @id:scn~composition.event-corrector-refuses-a-correction-of-an-unknown-event~1
  # Covers: req~correct-an-event-by-rewinding-and-replaying~1
  # Covers: uc~composition.event-corrector~1
  Scenario: Refuse a correction of an unknown event
    When the client application corrects version 9 of stream "acc-42", which holds 2 events
    Then the correction is refused with an error that names the stream and its last version

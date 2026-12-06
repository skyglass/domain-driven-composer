@pending
Feature: snapshotter
  A developer must be able to configure snapshots per aggregate, every so many events, at the declared points in time, or both, written inline or in the background, with a revision; loading, travelling back in time, and replaying after a correction must start from the latest usable snapshot and apply only the later events, and the result must equal a replay from the first event.

  @id:scn~composition.snapshotter-takes-a-snapshot-every-configured-number-of-events~1
  # Covers: req~rewind-and-replay-from-snapshots~1
  # Covers: uc~composition.snapshotter~1
  Scenario: Take a snapshot every configured number of events
    Given aggregate "account" takes a snapshot every 100 events
    When account "acc-42" reaches version 250
    Then snapshots exist at versions 100 and 200, and loading "acc-42" reads one snapshot and 50 events

  @id:scn~composition.snapshotter-rewinds-from-the-snapshot-before-the-time~1
  # Covers: req~rewind-and-replay-from-snapshots~1
  # Covers: uc~composition.snapshotter~1
  Scenario: Rewind from the snapshot before the time
    Given "acc-42" has daily snapshots and 10,000 events over a month
    When the client replays "acc-42" up to the 12th at 10:00
    Then it starts from the snapshot of the 11th and applies only the events after it, and the result equals a replay from the first event

  @id:scn~composition.snapshotter-discards-snapshots-after-a-corrected-event~1
  # Covers: req~rewind-and-replay-from-snapshots~1
  # Covers: uc~composition.snapshotter~1
  Scenario: Discard snapshots after a corrected event
    Given snapshots of "acc-42" at versions 100, 200, and 300
    When the event at version 150 is corrected
    Then the replay starts from the snapshot at version 100, the snapshots at 200 and 300 are rebuilt, and none is used while it is stale

  @id:scn~composition.snapshotter-ignores-a-snapshot-of-another-revision~1
  # Covers: req~rewind-and-replay-from-snapshots~1
  # Covers: uc~composition.snapshotter~1
  Scenario: Ignore a snapshot of another revision
    Given snapshots of "account" with revision "1"
    When the developer changes the snapshot revision to "2"
    Then loads replay from the first event until new snapshots of revision "2" exist

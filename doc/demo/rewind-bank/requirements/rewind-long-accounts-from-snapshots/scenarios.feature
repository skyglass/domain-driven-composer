@pending
Feature: rewind-long-accounts-from-snapshots
  Rewinding, replaying, and correcting an account with a long history must start from a snapshot and stay fast, with the same result as a replay from the first event.

  @integration
  @id:scn~rewind-bank.loads-a-busy-account-from-a-snapshot~1
  # Covers: req~rewind-bank.rewind-long-accounts-from-snapshots~1
  Scenario: Loads a Busy Account from a Snapshot
    Given "account" takes a snapshot every 100 events and "acc-42" has 10,000 events
    When "bank-app" loads "acc-42"
    Then it reads one snapshot and at most 99 events

  @integration
  @id:scn~rewind-bank.rewinds-to-tuesday-from-mondays-snapshot~1
  # Covers: req~rewind-bank.rewind-long-accounts-from-snapshots~1
  Scenario: Rewinds to Tuesday from Mondays Snapshot
    Given daily snapshots of "acc-42"
    When "bank-app" replays "acc-42" up to Tuesday 09:59
    Then it starts from Monday's snapshot, and the balance equals a replay from the first event

  @integration
  @id:scn~rewind-bank.corrects-an-old-deposit-from-the-snapshot-before-it~1
  # Covers: req~rewind-bank.rewind-long-accounts-from-snapshots~1
  Scenario: Corrects an Old Deposit from the Snapshot Before it
    Given snapshots of "acc-42" every 100 events and a wrong deposit at version 150
    When the bank corrects it
    Then the replay starts from the snapshot at version 100, the later snapshots are rebuilt, and the balance equals a replay from the first event

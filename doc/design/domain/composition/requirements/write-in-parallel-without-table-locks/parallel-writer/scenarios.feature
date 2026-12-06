@pending
Feature: parallel-writer
  Saves of different aggregates must never wait for each other: a save takes only the row locks of its own stream, a conflict on the same stream is refused by its expected version and retried, and processors read committed events in commit order through a visibility horizon instead of serializing writers with a table or global lock.

  @id:scn~composition.parallel-writer-saves-different-accounts-without-waiting~1
  # Covers: req~write-in-parallel-without-table-locks~1
  # Covers: uc~composition.parallel-writer~1
  Scenario: Save different accounts without waiting
    Given 50 sessions each save a different account at the same moment
    When the saves run
    Then none waits for another, and no lock on a whole table is taken (checked in "pg_locks")

  @id:scn~composition.parallel-writer-refuses-a-conflicting-save-of-the-same-stream~1
  # Covers: req~write-in-parallel-without-table-locks~1
  # Covers: uc~composition.parallel-writer~1
  Scenario: Refuse a conflicting save of the same stream
    Given two sessions loaded account "acc-42" at version 3
    When both save at the same moment
    Then one is stored as version 4 and the other is refused with a stale expected version and its retry succeeds

  @id:scn~composition.parallel-writer-reads-events-in-commit-order-without-gaps~1
  # Covers: req~write-in-parallel-without-table-locks~1
  # Covers: uc~composition.parallel-writer~1
  Scenario: Read events in commit order without gaps
    Given a long transaction took a position before a short one but commits after it
    When a processor reads the events
    Then it reads none past the oldest transaction still running, and later reads both in commit order without skipping one

  @id:scn~composition.parallel-writer-orders-the-locks-of-a-multi-aggregate-save~1
  # Covers: req~write-in-parallel-without-table-locks~1
  # Covers: uc~composition.parallel-writer~1
  Scenario: Order the locks of a multi-aggregate save
    Given two sessions each save accounts "acc-42" and "acc-7" in one transaction, in opposite order
    When they run at the same moment
    Then both lock in hash-key order and neither deadlocks

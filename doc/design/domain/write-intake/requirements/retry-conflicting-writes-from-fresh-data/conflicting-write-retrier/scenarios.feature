@pending
Feature: conflicting-write-retrier
  A client retries a write refused for a conflict from fresh data, as a new write.

  @id:scn~write-intake.conflicting-write-retrier-returns-the-refusal-for-the-same-key~1
  # Covers: req~retry-conflicting-writes-from-fresh-data~1
  # Covers: uc~write-intake.conflicting-write-retrier~1
  Scenario: Return the original refusal for a resubmission with the same key
    Given a write with idempotency key "k-7" was refused for a conflict at position 120
    When the producer submits the same write again with idempotency key "k-7"
    Then the answer is the original refusal
    And nothing is appended to the log

  @id:scn~write-intake.conflicting-write-retrier-accepts-a-retry-built-from-fresh-data~1
  # Covers: req~retry-conflicting-writes-from-fresh-data~1
  # Covers: uc~write-intake.conflicting-write-retrier~1
  Scenario: Accept a retry built from a read at or after the deciding position
    Given a write with idempotency key "k-7" was refused for a conflict at position 120
    And the producer read the row again at position 120
    When the producer submits a write built from that read with the new idempotency key "k-8"
    Then the submission is acknowledged as a new write

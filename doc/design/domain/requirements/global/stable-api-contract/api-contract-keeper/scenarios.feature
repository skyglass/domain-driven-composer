@pending
Feature: stable-api-contract
  Stable API contract: the minimal scenarios of this crosscutting requirement, which
  cover the requirement and no use case.

  @id:scn~write-intake.submit-write-statement-repeats-a-submission-safely~1
  # Covers: req~stable-api-contract~1
  # Covers: uc~operations.api-contract-keeper~1
  Scenario: Repeat a submission with the same idempotency key
    Given the producer submitted a transaction with idempotency key "k-1" and it was acknowledged
    When the producer submits the same transaction again with idempotency key "k-1"
    Then the answer is the original acknowledgement
    And nothing is appended to the log

  @id:scn~log-operations.skip-failed-log-entry-repeats-a-skip-safely~1
  # Covers: req~stable-api-contract~1
  # Covers: uc~operations.api-contract-keeper~1
  Scenario: Repeat a custom method whose state is already reached
    Given the failed entry at position 42 of target "subscriber-2" was skipped
    When the administrator skips position 42 of target "subscriber-2" again
    Then the answer says the entry is skipped
    And nothing else changes

  @id:scn~log-operations.view-service-information-announces-a-removal~1
  # Covers: req~stable-api-contract~1
  # Covers: uc~operations.api-contract-keeper~1
  Scenario: Announce the removal of an endpoint
    Given an endpoint is deprecated and will be removed on 2027-06-30
    When the producer calls the endpoint
    Then the answer carries a deprecation notice and the removal date 2027-06-30

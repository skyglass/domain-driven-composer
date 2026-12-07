@pending
Feature: transaction-checksum-verifier
  Every journal entry must carry a checksum of its transaction's rows chained to the checksum of the previous entry, computed on the reference; each subscriber must compute the same checksum from the rows it applied and stop applying, reporting the entry and the differing rows, when they differ, so that a lost, reordered, or changed transaction and a direct write to a subscriber are detected; an unreachable subscriber must not delay the client and must catch up in order.

  @id:scn~replication.transaction-checksum-verifier-verifies-an-applied-transaction-by-its-chained-checksum~1
  # Covers: req~verify-every-replicated-transaction-by-its-checksum~1
  # Covers: uc~replication.transaction-checksum-verifier~1
  Scenario: Verify an applied transaction by its chained checksum
    Given schema "bank" is replicable with subscriber "replica-1"
    When the client places account "acc-42" through the gateway
    Then the journal entry of that transaction has a checksum chained to the previous entry
    And "replica-1" computes the same checksum from the rows it applied

  @id:scn~replication.transaction-checksum-verifier-detects-a-direct-write-to-a-subscriber~1
  # Covers: req~verify-every-replicated-transaction-by-its-checksum~1
  # Covers: uc~replication.transaction-checksum-verifier~1
  Scenario: Detect a direct write to a subscriber
    Given someone changed the state row of account "acc-42" directly on "replica-1"
    When the next transaction of account "acc-42" is applied to "replica-1"
    Then "replica-1" stops applying and the administrator sees the entry and the differing row
    And the client keeps working on the reference

  @id:scn~replication.transaction-checksum-verifier-catches-up-after-a-subscriber-outage~1
  # Covers: req~verify-every-replicated-transaction-by-its-checksum~1
  # Covers: uc~replication.transaction-checksum-verifier~1
  Scenario: Catch up after a subscriber outage
    Given "replica-1" is unreachable
    When the client places accounts "acc-43" and "acc-44" through the gateway
    Then both saves succeed without waiting for "replica-1"
    And when "replica-1" is back, it applies both transactions in commit order and verifies their checksums

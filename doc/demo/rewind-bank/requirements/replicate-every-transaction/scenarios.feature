@pending
Feature: replicate-every-transaction
  Every transaction of the bank, corrections and decisions included, must reach the replica database in commit order with a checksum chained over every transaction.

  @component
  @id:scn~rewind-bank.replicates-a-transfer-with-its-checksum~1
  # Covers: req~rewind-bank.replicate-every-transaction~1
  Scenario: Replicates a Transfer with its Checksum
    When "bank-app" transfers 50 from "acc-42" to "acc-7"
    Then "pg-replica" shows the same rows of "account_event" and "account_state" and the same chained checksum

  @component
  @id:scn~rewind-bank.detects-a-direct-write-to-the-replica~1
  # Covers: req~rewind-bank.replicate-every-transaction~1
  Scenario: Detects a Direct Write to the Replica
    Given someone changes the balance of "acc-42" directly on "pg-replica"
    When the next transaction is replicated
    Then the checksum differs and the replica is marked "diverged" with error code and mitigation

@pending
Feature: subscriber-applier
  Every committed transaction of a replicable schema must be applied to each subscriber once, in commit order, with the subscriber's applied position stored in the same transaction.

  @id:scn~replication.subscriber-applier-applies-a-committed-transaction-to-each-subscriber~1
  # Covers: req~replicate-replicable-schemas-to-subscribers~1
  # Covers: uc~replication.subscriber-applier~1
  Scenario: Apply a committed transaction to each subscriber
    Given schema "bank" is replicable with subscriber "replica-1"
    When the client places account "acc-42" through the gateway
    Then "replica-1" holds the same events and state of account "acc-42" and its applied position advanced

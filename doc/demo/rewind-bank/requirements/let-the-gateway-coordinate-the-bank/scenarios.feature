@pending
Feature: let-the-gateway-coordinate-the-bank
  The gateway must coordinate the bank's nodes and keep replicating while its own lifecycles restart, so the bank's developers write no coordination code.

  @component
  @id:scn~rewind-bank.gives-a-new-bank-node-its-share~1
  # Covers: req~rewind-bank.let-the-gateway-coordinate-the-bank~1
  Scenario: Gives a New Bank Node its Share
    Given 3 `bank-app` nodes are registered with the gateway
    When a fourth node starts
    Then the gateway assigns it a share of every consumer group and of the account actors, with a new epoch

  @component
  @id:scn~rewind-bank.fences-a-paused-bank-node~1
  # Covers: req~rewind-bank.let-the-gateway-coordinate-the-bank~1
  Scenario: Fences a Paused Bank Node
    Given a `bank-app` node is paused longer than its heartbeat timeout and its segments move
    When it resumes and confirms an event
    Then the gateway refuses it for its old epoch, and the node rejoins

  @component
  @id:scn~rewind-bank.keeps-replicating-after-a-gateway-restart~1
  # Covers: req~rewind-bank.let-the-gateway-coordinate-the-bank~1
  Scenario: Keeps Replicating After a Gateway Restart
    Given the applier of "pg-replica" is at position 120
    When the gateway restarts during transfers
    Then the applier recovers from its events and "pg-replica" continues at 121 with the same checksum

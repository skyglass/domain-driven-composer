@pending
Feature: gateway-actor-host
  The gateway must run its own lifecycles as event-sourced actors on the product's actor host, the way a client application does: one journal reader per reference database, one applier per subscriber, one configuration applier per instance, and one process per promotion, each recovered from its events after a restart, readable as of any time, supervised, and placed on one gateway instance at a time.

  @id:scn~operations.gateway-actor-host-recovers-a-subscribers-applier-after-a-restart~1
  # Covers: req~host-the-gateways-own-lifecycles-as-actors~1
  # Covers: uc~operations.gateway-actor-host~1
  Scenario: Recover a subscriber's applier after a restart
    Given the applier actor of subscriber "replica-1" applied transactions up to position 120
    When the gateway restarts
    Then the applier is recovered from its events and continues at position 121 with the same chained checksum

  @id:scn~operations.gateway-actor-host-shows-an-appliers-lifecycle-as-of-a-time~1
  # Covers: req~host-the-gateways-own-lifecycles-as-actors~1
  # Covers: uc~operations.gateway-actor-host~1
  Scenario: Show an applier's lifecycle as of a time
    Given "replica-1" was unreachable from 10:00 to 10:05
    When the administrator reads the applier of "replica-1" as of 10:02
    Then it was "waiting for subscriber", with its last applied position and the next retry

  @id:scn~operations.gateway-actor-host-parks-a-transaction-a-subscriber-refuses~1
  # Covers: req~host-the-gateways-own-lifecycles-as-actors~1
  # Covers: uc~operations.gateway-actor-host~1
  Scenario: Park a transaction a subscriber refuses
    Given "replica-1" refuses a transaction with a constraint error on every retry of the policy
    Then the transaction is a dead letter of the applier, later transactions for "replica-1" wait, and other subscribers continue

  @id:scn~operations.gateway-actor-host-places-each-gateway-actor-on-one-instance~1
  # Covers: req~host-the-gateways-own-lifecycles-as-actors~1
  # Covers: uc~operations.gateway-actor-host~1
  Scenario: Place each gateway actor on one instance
    Given two gateway instances and subscribers "replica-1" and "replica-2"
    Then each applier runs on exactly one instance, the journal reader of the reference runs on one, and a stopped instance's actors move to the other

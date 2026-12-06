@pending
Feature: consumer-group-coordinator
  A developer must be able to put event handlers into named consumer groups (`@ConsumerGroup`), each receiving every event once, split into a configured number of segments that the running nodes of the application claim and rebalance in the database, so that the number of nodes can change without configuration of the others and without losing or repeating an event.

  @id:scn~composition.consumer-group-coordinator-delivers-each-event-once-per-group~1
  # Covers: req~group-event-handlers-into-consumer-groups~1
  # Covers: uc~composition.consumer-group-coordinator~1
  Scenario: Deliver each event once per group
    Given consumer groups "statements" and "notifications" both handle "MoneyDeposited"
    When one deposit is stored
    Then each group handles it exactly once

  @id:scn~composition.consumer-group-coordinator-splits-a-group-across-nodes~1
  # Covers: req~group-event-handlers-into-consumer-groups~1
  # Covers: uc~composition.consumer-group-coordinator~1
  Scenario: Split a group across nodes
    Given consumer group "statements" has 12 segments and 3 nodes run
    When 3,000 events arrive
    Then each node claims 4 segments and every event is handled once, in order within its stream

  @id:scn~composition.consumer-group-coordinator-rebalances-when-a-node-joins-or-stops~1
  # Covers: req~group-event-handlers-into-consumer-groups~1
  # Covers: uc~composition.consumer-group-coordinator~1
  Scenario: Rebalance when a node joins or stops
    Given 3 nodes share 12 segments of "statements"
    When a fourth node starts, and later one node stops without warning
    Then the segments are redistributed after the claim timeout, and no event is lost or handled twice in derived data

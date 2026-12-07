@pending
Feature: actor-coordinator
  The gateway must coordinate the nodes of client applications: a node registers with the gateway, the gateway assigns the segments of consumer groups and actors to the registered nodes, rebalances them when nodes join or leave, and fences a node that lost its segments with an epoch, keeping memberships and assignments as event-sourced aggregates in the configuration database, so clients need no coordination of their own.

  @id:scn~operations.actor-coordinator-assigns-segments-to-a-new-node~1
  # Covers: req~coordinate-client-actors-through-the-gateway~1
  # Covers: uc~operations.actor-coordinator~1
  Scenario: Assign segments to a new node
    Given 3 nodes of "bank-app" share 12 segments of "statements"
    When a fourth node registers with the gateway
    Then the gateway assigns it 3 segments with a new epoch, and the others release them

  @id:scn~operations.actor-coordinator-fences-a-node-that-lost-its-segments~1
  # Covers: req~coordinate-client-actors-through-the-gateway~1
  # Covers: uc~operations.actor-coordinator~1
  Scenario: Fence a node that lost its segments
    Given a node of "bank-app" missed its heartbeats and its segments moved
    When it tries to confirm events of a segment it lost
    Then the gateway refuses the confirmation for its old epoch with an error code and a mitigation

  @id:scn~operations.actor-coordinator-keeps-assignments-across-gateway-instances~1
  # Covers: req~coordinate-client-actors-through-the-gateway~1
  # Covers: uc~operations.actor-coordinator~1
  Scenario: Keep assignments across gateway instances
    Given nodes of "bank-app" are connected to different gateway instances
    Then every instance sees the same memberships and assignments from the configuration database

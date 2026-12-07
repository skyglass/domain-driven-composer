@pending
Feature: actor-host
  Each aggregate instance must run as an actor on the one node that owns its segment: its commands queue in a bounded mailbox and run one at a time, its state stays in memory while it is active and is recovered from its snapshot and events, it is passivated when idle, it is restarted from its events when a handler fails, and it moves to another node when its node stops, so that commands of one aggregate never conflict and the events stay the only source of truth.

  @id:scn~composition.actor-host-runs-the-commands-of-an-aggregate-one-at-a-time~1
  # Covers: req~host-aggregates-as-event-sourced-actors~1
  # Covers: uc~composition.actor-host~1
  Scenario: Run the commands of an aggregate one at a time
    Given 100 deposits to account "acc-42" arrive at the same moment on three nodes
    When the actor of "acc-42" handles them
    Then they run one after the other on the node that owns "acc-42", with versions 2 to 101 and no stale expected version

  @id:scn~composition.actor-host-passivates-an-idle-actor-and-recovers-it~1
  # Covers: req~host-aggregates-as-event-sourced-actors~1
  # Covers: uc~composition.actor-host~1
  Scenario: Passivate an idle actor and recover it
    Given the actor of "acc-42" has been idle longer than its passivation time
    When the next command for "acc-42" arrives
    Then the actor is recovered from its latest snapshot and the later events, and handles the command

  @id:scn~composition.actor-host-moves-actors-when-a-node-stops~1
  # Covers: req~host-aggregates-as-event-sourced-actors~1
  # Covers: uc~composition.actor-host~1
  Scenario: Move actors when a node stops
    Given the node that owns "acc-42" stops without warning
    When the next command for "acc-42" arrives
    Then another node takes the segment after the claim timeout, recovers the actor, and a save by the old owner would be refused by its expected version

  @id:scn~composition.actor-host-restarts-an-actor-whose-handler-fails~1
  # Covers: req~host-aggregates-as-event-sourced-actors~1
  # Covers: uc~composition.actor-host~1
  Scenario: Restart an actor whose handler fails
    Given a command handler of "account" throws an unexpected error
    When the command is retried with backoff and fails three times
    Then the actor is restarted from its events after each failure, and the command is parked as a dead letter

  @id:scn~composition.actor-host-refuses-a-command-when-the-mailbox-is-full~1
  # Covers: req~host-aggregates-as-event-sourced-actors~1
  # Covers: uc~composition.actor-host~1
  Scenario: Refuse a command when the mailbox is full
    Given the mailbox of "acc-42" holds its capacity of 1,000 commands
    When another command for "acc-42" arrives
    Then it is refused at once with a warning code and the mitigation to retry later

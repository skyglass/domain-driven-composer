@pending
Feature: actor-compiler
  A developer must be able to write an event-sourced actor that is not an aggregate with the product's own annotations (`@EventSourcedActor`, `@ActorMessageHandler`, `@ActorSettings`), without any third-party actor or event-sourcing framework: the composer generates its tables like an aggregate's, and the actor host gives it the same mailbox, recovery, passivation, supervision, deadlines, and once-only effects.

  @id:scn~composition.actor-compiler-compiles-an-event-sourced-actor~1
  # Covers: req~describe-actors-with-the-products-own-annotations~1
  # Covers: uc~composition.actor-compiler~1
  Scenario: Compile an event-sourced actor
    Given class "FraudWatch" is annotated as event-sourced actor "fraud-watch" keyed by "customerId" with a mailbox of 100
    When the developer builds the application
    Then the domain schema describes actor "fraud-watch", and "fraud_watch_event", "fraud_watch_current", and "fraud_watch_snapshot" are generated

  @id:scn~composition.actor-compiler-sends-a-command-from-an-actor~1
  # Covers: req~describe-actors-with-the-products-own-annotations~1
  # Covers: uc~composition.actor-compiler~1
  Scenario: Send a command from an actor
    Given actor "fraud-watch" of "anna" sees a third withdrawal within a minute
    When its message handler sends "BlockCard" for "card-1"
    Then the command is recorded in the actor's outbox with its own event, and the account applies it once

  @id:scn~composition.actor-compiler-keeps-the-build-free-of-other-frameworks~1
  # Covers: req~describe-actors-with-the-products-own-annotations~1
  # Covers: uc~composition.actor-compiler~1
  Scenario: Keep the build free of other frameworks
    When a module adds a runtime dependency outside the allowed list
    Then the build fails with an error code that names the dependency

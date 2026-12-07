@pending
Feature: process-manager-runner
  A developer must be able to coordinate several aggregates with a process manager: a class marked `@ProcessManager` whose `@ProcessEventHandler(associationProperty)` methods receive the events that carry the same value of that property, with markers for the event that starts an instance and the event that ends it; each instance's state is event-sourced, so it can be read as of any time and replayed, and any application instance can continue it.

  @id:scn~composition.process-manager-runner-starts-a-process-on-its-first-event~1
  # Covers: req~coordinate-aggregates-with-process-managers~1
  # Covers: uc~composition.process-manager-runner~1
  Scenario: Start a process on its first event
    Given process manager "TransferProcess" starts on "TransferRequested" and associates by "transferId"
    When transfer "t-1" from "acc-42" to "acc-7" is requested
    Then an instance of "TransferProcess" for "t-1" exists and sends "Withdraw" to "acc-42"

  @id:scn~composition.process-manager-runner-routes-events-by-their-association-property~1
  # Covers: req~coordinate-aggregates-with-process-managers~1
  # Covers: uc~composition.process-manager-runner~1
  Scenario: Route events by their association property
    Given instances of "TransferProcess" for "t-1" and "t-2"
    When "MoneyWithdrawn" with "transferId" "t-2" is stored
    Then only the instance for "t-2" handles it

  @id:scn~composition.process-manager-runner-ends-a-process-and-keeps-its-history~1
  # Covers: req~coordinate-aggregates-with-process-managers~1
  # Covers: uc~composition.process-manager-runner~1
  Scenario: End a process and keep its history
    When "TransferCompleted" for "t-1" is stored
    Then the instance for "t-1" ends, receives no more events, and its history can be read as of any time

  @id:scn~composition.process-manager-runner-continues-a-process-on-another-instance~1
  # Covers: req~coordinate-aggregates-with-process-managers~1
  # Covers: uc~composition.process-manager-runner~1
  Scenario: Continue a process on another instance
    Given application instance A handled "TransferRequested" for "t-1" and stopped
    When "MoneyWithdrawn" for "t-1" is stored
    Then application instance B continues the process from its events and completes "t-1"

@pending
Feature: watch-for-fraud-with-an-actor
  A fraud watch per customer, written as an event-sourced actor with the product's own annotations, must block a card after three withdrawals within a minute, as an event of its own, on whichever node owns the customer.

  @domain @integration
  @id:scn~rewind-bank.blocks-a-card-after-three-quick-withdrawals~1
  # Covers: req~rewind-bank.watch-for-fraud-with-an-actor~1
  Scenario: Blocks a Card After Three Quick Withdrawals
    Given "anna" withdraws with "card-1" at 10:00:00, 10:00:20, and 10:00:40
    Then actor "fraud-watch" of "anna" records "SuspiciousActivityDetected" and sends "BlockCard" for "card-1", applied once

  @component
  @id:scn~rewind-bank.keeps-watching-after-a-node-dies~1
  # Covers: req~rewind-bank.watch-for-fraud-with-an-actor~1
  Scenario: Keeps Watching After a Node Dies
    Given the node that owns "fraud-watch" of "anna" dies after her second withdrawal
    When she withdraws a third time within the minute
    Then the actor is recovered on another node from its events and still blocks "card-1"

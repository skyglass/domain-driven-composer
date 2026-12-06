@pending
Feature: subscriber-promoter
  When the reference database has been unreachable for longer than the configured time, the gateway must promote the most advanced subscriber to reference and route new sessions to it; a shorter outage must promote nothing.

  @id:scn~replication.subscriber-promoter-promotes-the-most-advanced-subscriber~1
  # Covers: req~promote-a-subscriber-when-the-reference-is-down~1
  # Covers: uc~replication.subscriber-promoter~1
  Scenario: Promote the most advanced subscriber
    Given the promotion time is 30 seconds and "replica-1" is the most advanced subscriber
    When the reference is unreachable for 31 seconds
    Then "replica-1" becomes the reference and new sessions run on it

  @id:scn~replication.subscriber-promoter-promotes-nothing-after-a-short-outage~1
  # Covers: req~promote-a-subscriber-when-the-reference-is-down~1
  # Covers: uc~replication.subscriber-promoter~1
  Scenario: Promote nothing after a short outage
    Given the promotion time is 30 seconds
    When the reference is unreachable for 10 seconds
    Then the reference stays the same

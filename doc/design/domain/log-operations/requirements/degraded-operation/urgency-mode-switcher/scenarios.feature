@pending
Feature: urgency-mode-switcher
  Delete nothing while no subscriber can be promoted.

  @id:scn~transaction-log.urgency-mode-switcher-deletes-nothing-without-a-promotable-subscriber~1
  # Covers: req~degraded-operation~1
  # Covers: uc~transaction-log.urgency-mode-switcher~1
  Scenario: Delete nothing while no subscriber can be promoted
    Given the reference database is unreachable and no promotable subscriber is ready
    When auto-promote-after has passed
    Then retention deletes no segment and a critical alert is raised

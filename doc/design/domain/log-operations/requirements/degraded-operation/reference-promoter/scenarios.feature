@pending
Feature: reference-promoter
  Fence the old reference when a subscriber is promoted.

  @id:scn~transaction-log.reference-promoter-fences-the-old-reference~1
  # Covers: req~degraded-operation~1
  # Covers: uc~transaction-log.reference-promoter~1
  Scenario: Fence the old reference when a subscriber is promoted
    Given subscriber "dr" is ready and promotable at reference epoch 3
    When a majority promotes subscriber "dr"
    Then the reference epoch is 4 and the old reference is fenced

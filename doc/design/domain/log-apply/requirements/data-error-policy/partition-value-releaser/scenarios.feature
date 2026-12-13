@pending
Feature: partition-value-releaser
  Release the writes held on a partition value.

  @id:scn~log-apply.partition-value-releaser-releases-held-writes~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-apply.partition-value-releaser~1
  Scenario: Release the writes held on a partition value
    Given later writes on partition value "EU" are held after a refused write
    When administrator "alice" discards the refused write
    Then the held writes on partition value "EU" are applied in order

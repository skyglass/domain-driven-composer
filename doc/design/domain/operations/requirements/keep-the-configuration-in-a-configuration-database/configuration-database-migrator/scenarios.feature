@pending
Feature: configuration-database-migrator
  Every instance must keep its shared settings in the configuration database and migrate it with Flyway at startup; several instances starting at once must migrate it exactly once.

  @id:scn~operations.configuration-database-migrator-migrates-an-empty-configuration-database~1
  # Covers: req~keep-the-configuration-in-a-configuration-database~1
  # Covers: uc~operations.configuration-database-migrator~1
  Scenario: Migrate an empty configuration database
    Given an empty configuration database
    When an instance starts
    Then the configuration database is at the latest migration

  @id:scn~operations.configuration-database-migrator-migrates-once-when-instances-start-together~1
  # Covers: req~keep-the-configuration-in-a-configuration-database~1
  # Covers: uc~operations.configuration-database-migrator~1
  Scenario: Migrate once when instances start together
    When two instances start at the same time on an empty configuration database
    Then each migration ran exactly once and both instances become ready

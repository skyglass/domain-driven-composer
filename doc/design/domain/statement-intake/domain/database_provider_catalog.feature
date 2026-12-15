@domain
Feature: Database Provider Catalog
  Decides whether an instance may start with the database providers it found.

  @id:scn~domain-database-provider-catalog_lists-the-providers-found~1
  # Covers: dom~database-provider-catalog~1
  # Needs: at
  Scenario: The Providers Found Are Listed
    Given the providers "postgresql" and "test" are found
    And reference "rewind-bank" names provider "postgresql"
    When the catalog decides
    Then it lists the providers "postgresql" and "test"

  @id:scn~domain-database-provider-catalog_refuses-a-provider-that-cannot-be-loaded~1
  # Covers: dom~database-provider-catalog~1
  # Needs: at
  Scenario: A Provider That Cannot Be Loaded Refuses the Start
    Given the providers "postgresql" and "test" are found
    And a provider cannot be loaded because "Provider com.example.Missing not found"
    When the catalog decides
    Then it refuses with "E-SGC-47" naming "Provider com.example.Missing not found"

  @id:scn~domain-database-provider-catalog_refuses-two-providers-of-one-name~1
  # Covers: dom~database-provider-catalog~1
  # Needs: at
  Scenario: Two Providers of One Name Refuse the Start
    Given the providers "postgresql" and "postgresql" are found
    When the catalog decides
    Then it refuses with "E-SGC-48" naming "postgresql"

  @id:scn~domain-database-provider-catalog_refuses-a-reference-whose-provider-is-missing~1
  # Covers: dom~database-provider-catalog~1
  # Needs: at
  Scenario: A Reference Whose Provider Is Missing Refuses the Start
    Given the providers "postgresql" and "test" are found
    And reference "lake" names provider "iceberg"
    When the catalog decides
    Then it refuses with "E-SGC-49" naming "lake"

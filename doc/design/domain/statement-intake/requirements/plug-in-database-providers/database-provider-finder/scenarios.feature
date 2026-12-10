Feature: database-provider-finder
  The gateway must find the database providers installed beside it, show in its readiness which providers an instance found, and refuse to start, with an error code and a mitigation, when a reference names a provider that is not installed, when two providers claim the same name, or when a provider cannot be loaded.

  @id:scn~statement-intake.database-provider-finder-shows-the-providers-in-readiness~1
  # Covers: req~plug-in-database-providers~1
  # Covers: uc~statement-intake.database-provider-finder~1
  # Needs: at
  Scenario: Show the providers an instance found in its readiness
    Given the providers "postgresql" and "test" are installed
    When the instance starts
    Then its readiness lists the providers "postgresql" and "test"

  @id:scn~statement-intake.database-provider-finder-refuses-a-reference-whose-provider-is-missing~1
  # Covers: req~plug-in-database-providers~1
  # Covers: uc~statement-intake.database-provider-finder~1
  # Needs: at
  Scenario: Refuse to start when a reference names a provider that is not installed
    Given the provider "postgresql" is installed
    And reference "lake" is at "iceberg://catalog.bank.example/lake"
    When the instance starts
    Then it refuses to start with an error code naming reference "lake" and provider "iceberg", and a mitigation to install the provider or correct the address

  @id:scn~statement-intake.database-provider-finder-refuses-two-providers-of-one-name~1
  # Covers: req~plug-in-database-providers~1
  # Covers: uc~statement-intake.database-provider-finder~1
  # Needs: at
  Scenario: Refuse to start when two providers claim the same name
    Given two installed providers are both named "postgresql"
    When the instance starts
    Then it refuses to start with an error code naming provider "postgresql" and both providers, and a mitigation to remove one of them

  @id:scn~statement-intake.database-provider-finder-refuses-a-provider-that-cannot-be-loaded~1
  # Covers: req~plug-in-database-providers~1
  # Covers: uc~statement-intake.database-provider-finder~1
  # Needs: at
  Scenario: Refuse to start when a provider cannot be loaded
    Given an installed provider fails to load
    When the instance starts
    Then it refuses to start with an error code naming the provider's reason, and a mitigation to replace its jar

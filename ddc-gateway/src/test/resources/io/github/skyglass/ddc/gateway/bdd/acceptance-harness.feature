Feature: acceptance-harness
  The Cucumber harness runs scenarios against the running gateway with its
  configuration database, and traces them with OpenFastTrace like every
  use-case scenario (ADR-7, ADR-8).

  @id:scn~acceptance-harness.run-a-scenario-against-the-application~1
  # Covers: dsn~cucumber-acceptance-tests~1
  # Needs: at
  Scenario: Run a scenario against the running application
    Given the configuration database is migrated
    When the health endpoint is requested
    Then the application reports status "UP"

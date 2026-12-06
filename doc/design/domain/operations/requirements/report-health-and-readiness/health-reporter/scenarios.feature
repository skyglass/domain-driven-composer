@pending
Feature: health-reporter
  Every instance must report liveness and readiness over HTTP, readiness including the configuration database, the reference database, and the readiness check of access.

  @id:scn~operations.health-reporter-reports-not-ready-while-the-configuration-database-is-down~1
  # Covers: req~report-health-and-readiness~1
  # Covers: uc~operations.health-reporter~1
  Scenario: Report not ready while the configuration database is down
    Given the configuration database is unreachable
    When the administrator asks an instance for its readiness
    Then it answers not ready and names the configuration database

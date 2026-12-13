@pending
Feature: reference-migration-runner
  Stop a failed migration at a consistent version.

  @id:scn~log-apply.reference-migration-runner-stops-at-a-consistent-version~1
  # Covers: req~safe-ddl~5
  # Covers: uc~log-apply.reference-migration-runner~1
  Scenario: Stop a failed migration at a consistent version
    Given a migration with scripts "V1__orders.sql" and "V2__items.sql" passed its barrier
    When script "V2__items.sql" fails on the reference database
    Then the reference database stays at the version of "V1__orders.sql" and the file and line are reported

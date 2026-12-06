@pending
Feature: grant-readiness-checker
  An instance must report ready only when every role and grant it needs, provided by the DBA, exists; otherwise it must report each missing role or grant, and must never create or grant one itself.

  @id:scn~access.grant-readiness-checker-reports-ready-when-every-grant-exists~1
  # Covers: req~check-the-provided-grants-at-readiness~1
  # Covers: uc~access.grant-readiness-checker~1
  Scenario: Report ready when every grant exists
    Given the DBA provided every role and grant the gateway needs
    When the instance checks its readiness
    Then it reports ready

  @id:scn~access.grant-readiness-checker-names-a-missing-grant~1
  # Covers: req~check-the-provided-grants-at-readiness~1
  # Covers: uc~access.grant-readiness-checker~1
  Scenario: Name a missing grant
    Given the configuration role lacks the grant "USAGE" on schema "ddc"
    When the instance checks its readiness
    Then it reports not ready and names the missing grant, and grants nothing

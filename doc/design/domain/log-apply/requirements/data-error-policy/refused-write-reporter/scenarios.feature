@pending
Feature: refused-write-reporter
  Report a write refused at apply.

  @id:scn~log-operations.refused-write-reporter-reports-the-refused-write~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-operations.refused-write-reporter~1
  Scenario: Report a write refused at apply
    Given log transaction "t-7" was acknowledged and then refused at apply
    When the refusal is reported
    Then transaction "t-7" is reported as refused, an alert is raised, and the metric grows by 1

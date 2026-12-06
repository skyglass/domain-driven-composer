@pending
Feature: administrator-action-recorder
  Every change made through the admin REST API must be recorded, as an event of the changed aggregate, with the administrator's name, the time, the change, and its outcome, and an auditor must be able to list the record, through the admin REST API and with SQL.

  @id:scn~operations.administrator-action-recorder-records-a-setting-change~1
  # Covers: req~audit-administrator-actions~1
  # Covers: uc~operations.administrator-action-recorder~1
  Scenario: Record a setting change
    When administrator "ada" changes a setting through the admin REST API
    Then the audit lists the change with "ada", the time, and the outcome

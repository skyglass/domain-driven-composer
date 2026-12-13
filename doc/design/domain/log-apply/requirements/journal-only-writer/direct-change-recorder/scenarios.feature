@pending
Feature: direct-change-recorder
  Report a direct change to a logged table.

  @id:scn~write-intake.direct-change-recorder-reports-a-direct-change-to-a-logged-table~1
  # Covers: req~journal-only-writer~1
  # Covers: uc~write-intake.direct-change-recorder~1
  Scenario: Report a direct change to a logged table
    Given table "SALES.ORDERS" is logged
    When a reference execution changed table "SALES.ORDERS"
    Then a direct change is reported and an alert is raised

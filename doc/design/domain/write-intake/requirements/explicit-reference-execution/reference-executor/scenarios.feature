@pending
Feature: reference-executor
  A client runs a statement outside the log only after choosing the limits that come with it.

  @id:scn~write-intake.reference-executor-runs-on-a-static-reference~1
  # Covers: req~explicit-reference-execution~1
  # Covers: uc~write-intake.reference-executor~1
  Scenario: Run a statement on a static reference
    Given the reference is static
    When client "reports-service" runs "CREATE TABLE REPORTS_TMP.SUMMARY (ID DECIMAL(18,0))" with reference execution REQUIRE_STATIC_REFERENCE
    Then the statement runs on the reference and its result is returned

  @id:scn~write-intake.reference-executor-refuses-a-reference-that-is-not-static~1
  # Covers: req~explicit-reference-execution~1
  # Covers: uc~write-intake.reference-executor~1
  Scenario: Refuse a statement that requires a static reference when the reference can be replaced
    Given the reference is not static
    When client "reports-service" runs "CREATE TABLE REPORTS_TMP.SUMMARY (ID DECIMAL(18,0))" with reference execution REQUIRE_STATIC_REFERENCE
    Then the answer is a problem detail with status 409 and reason "REFERENCE_NOT_STATIC"
    And nothing is run

  @id:scn~write-intake.reference-executor-refuses-a-write-to-a-logged-table~1
  # Covers: req~explicit-reference-execution~1
  # Covers: uc~write-intake.reference-executor~1
  Scenario: Refuse a write to a logged table even with reference execution
    Given SALES is a replicable virtual schema
    When client "reports-service" runs "DELETE FROM SALES.ORDERS WHERE ID = 7" with reference execution CURRENT_REFERENCE_ONLY
    Then the answer is a problem detail with status 422 and reason "NOT_TRANSACTIONAL"
    And nothing is run

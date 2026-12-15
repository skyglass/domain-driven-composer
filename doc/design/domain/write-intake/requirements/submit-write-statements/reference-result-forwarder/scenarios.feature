@pending
Feature: reference-result-forwarder
  Forward the reference database's result.

  @id:scn~write-intake.reference-result-forwarder-forwards-the-result~2
  # Covers: req~submit-write-statements~5
  # Covers: uc~write-intake.reference-result-forwarder~1
  Scenario: Forward the reference database's result
    Given client "orders-service" sends a statement with the marker /* sgc: reference-execution */ through its driver
    When the statement runs on the reference database
    Then the client receives PostgreSQL's result unchanged

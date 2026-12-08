@pending
Feature: error-answerer
  Every error the product reports, in the build, in the protocol, and in the REST API, must carry a stable error code and say what to do; the REST API answers with problem details.

  @id:scn~operations.error-answerer-answers-a-rest-error-with-a-problem-detail~1
  # Covers: req~answer-errors-with-codes-and-mitigations~1
  # Covers: uc~operations.error-answerer~1
  Scenario: Answer a REST error with a problem detail
    When the administrator changes a setting that does not exist
    Then the answer is a problem detail with status 404, an error code, and a mitigation

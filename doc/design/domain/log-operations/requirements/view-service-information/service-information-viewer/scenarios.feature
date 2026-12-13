@pending
Feature: service-information-viewer
  A producer, operator, or administrator learns which product version a
  service instance runs and which API version it serves, so that a client can
  check that it is compatible before it sends work.

  @id:scn~log-operations.service-information-viewer-shows-the-versions~1
  # Covers: req~view-service-information~1
  # Covers: uc~log-operations.service-information-viewer~1
  Scenario: Show the product version and the API version
    Given the service instance runs product version "0.3.0"
    When the caller requests the service information
    Then the service information shows product version "0.3.0" and API version "v1"

@pending
Feature: operator-ui-status-viewer
  An operator signs in to the web UI and sees the log status, which the UI reads only through the public REST API.

  @id:scn~log-operations.operator-ui-status-viewer-shows-the-log-status-in-the-web-ui~1
  # Covers: req~operator-web-ui~2
  # Covers: uc~log-operations.operator-ui-status-viewer~1
  Scenario: Show an operator the log status in the web UI
    Given operator "olga" signs in to the web UI
    When she opens the log status page
    Then she sees the log head and, per target, its applied position and lag
    And the page got them only from the public REST API

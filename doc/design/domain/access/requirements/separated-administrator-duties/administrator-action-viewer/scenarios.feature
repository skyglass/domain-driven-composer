@pending
Feature: administrator-action-viewer
  The auditor reads what administrators did, newest first, and changes nothing.

  @id:scn~access.administrator-action-viewer-newest-first~1
  # Covers: req~separated-administrator-duties~1
  # Covers: uc~access.administrator-action-viewer~1
  Scenario: The auditor reads the administrator actions page by page, newest first
    Given security administrator "ada" refreshed the signing keys
    And security administrator "ada" allowed statement class "MAINTENANCE" for client "orders-service" in schema "SALES"
    And auditor "aria" is authenticated
    When the caller lists the administrator actions, 1 per page, until no next page is left
    Then the administrator actions are, newest first:
      | administrator | action                  | schema | client         | result    |
      | ada           | CHANGE_STATEMENT_POLICY | SALES  | orders-service | SUCCEEDED |
      | ada           | REFRESH_SIGNING_KEYS    |        |                | SUCCEEDED |

  @id:scn~access.administrator-action-viewer-refuses-an-operator~1
  # Covers: req~separated-administrator-duties~1
  # Covers: uc~access.administrator-action-viewer~1
  Scenario: An operator cannot read the administrator actions
    Given operator "olga" is authenticated
    When the caller lists the administrator actions
    Then the administrator actions response status is 403

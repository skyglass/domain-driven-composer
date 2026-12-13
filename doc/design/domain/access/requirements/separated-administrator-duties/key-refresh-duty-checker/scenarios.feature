@pending
Feature: key-refresh-duty-checker
  Only a security administrator refreshes the signing keys.

  @id:scn~access.key-refresh-duty-checker-by-a-security-administrator~1
  # Covers: req~separated-administrator-duties~1
  # Covers: uc~access.key-refresh-duty-checker~1
  Scenario: A security administrator refreshes the signing keys, and the refresh is audited
    Given security administrator "ada" is authenticated
    When the caller refreshes the signing keys
    Then the refresh answers the signing keys in use
    And the audit records that "ada" refreshed the signing keys

  @id:scn~access.key-refresh-duty-checker-refuses-an-operator~1
  # Covers: req~separated-administrator-duties~1
  # Covers: uc~access.key-refresh-duty-checker~1
  Scenario: An operator cannot refresh the signing keys
    Given operator "olga" is authenticated
    When the caller refreshes the signing keys
    Then the refresh response status is 403

  @id:scn~access.key-refresh-duty-checker-refuses-an-auditor~1
  # Covers: req~separated-administrator-duties~1
  # Covers: uc~access.key-refresh-duty-checker~1
  Scenario: An auditor cannot refresh the signing keys
    Given auditor "aria" is authenticated
    When the caller refreshes the signing keys
    Then the refresh response status is 403

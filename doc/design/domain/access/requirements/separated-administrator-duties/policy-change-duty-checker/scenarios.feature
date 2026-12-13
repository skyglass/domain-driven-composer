@pending
Feature: policy-change-duty-checker
  Only a security administrator changes a statement policy.

  Background:
    Given the access model declares client "orders-service" for schema "SALES"

  @id:scn~access.policy-change-duty-checker-by-a-security-administrator~1
  # Covers: req~separated-administrator-duties~1
  # Covers: uc~access.policy-change-duty-checker~1
  Scenario: A security administrator changes a client's statement policy, and the change is audited
    Given security administrator "ada" is authenticated
    When the caller allows statement class "MAINTENANCE" for client "orders-service" in schema "SALES"
    Then the statement policy of client "orders-service" in schema "SALES" allows "MAINTENANCE"
    And the audit records that "ada" changed the statement policy of client "orders-service" in schema "SALES"

  @id:scn~access.policy-change-duty-checker-refuses-a-schema-administrator~1
  # Covers: req~separated-administrator-duties~1
  # Covers: uc~access.policy-change-duty-checker~1
  Scenario: A schema administrator cannot change a statement policy
    Given schema administrator "sam" of schema "SALES" is authenticated
    When the caller allows statement class "MAINTENANCE" for client "orders-service" in schema "SALES"
    Then the statement policy response status is 403

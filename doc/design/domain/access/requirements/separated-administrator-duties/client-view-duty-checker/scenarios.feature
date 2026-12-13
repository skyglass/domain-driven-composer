@pending
Feature: client-view-duty-checker
  A schema administrator reads the clients of its own schemas only.

  Background:
    Given the access model declares client "orders-service" for schema "SALES"

  @id:scn~access.client-view-duty-checker-by-its-schema-administrator~1
  # Covers: req~separated-administrator-duties~1
  # Covers: uc~access.client-view-duty-checker~1
  Scenario: A schema administrator reads the clients of its schema
    Given schema administrator "sam" of schema "SALES" is authenticated
    When the caller lists the clients of schema "SALES"
    Then the list names client "orders-service"

  @id:scn~access.client-view-duty-checker-refuses-another-schemas-administrator~1
  # Covers: req~separated-administrator-duties~1
  # Covers: uc~access.client-view-duty-checker~1
  Scenario Outline: A schema administrator is refused another schema the same way, whether it exists or not
    Given schema administrator "sam" of schema "BILLING" is authenticated
    When the caller lists the clients of schema "<schema>"
    Then the clients response status is 403

    Examples:
      | schema         |
      | SALES          |
      | NO_SUCH_SCHEMA |

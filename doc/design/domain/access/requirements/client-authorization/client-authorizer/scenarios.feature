@pending
Feature: client-authorizer
  Access decides whether an authenticated client may perform one read or
  write in a schema. A suitable schema role and a fresh PostgreSQL grant snapshot
  must both allow the operation; a refusal does not disclose a missing grant
  to a client that lacks the schema role.

  @id:scn~access.client-authorizer-allows-a-matching-role-and-grant~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.client-authorizer~1
  Scenario: Allow a writer with a matching fresh grant
    Given client "orders-service" has schema role "WRITER" for schema "SALES"
    And the fresh grant snapshot allows its required INSERT grant on "SALES.ORDERS"
    When access authorizes a write to "SALES.ORDERS"
    Then access returns "ALLOWED"

  @id:scn~access.client-authorizer-refuses-a-reader-write~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.client-authorizer~1
  Scenario: Refuse a write by a reader
    Given client "reports-service" has schema role "READER" for schema "SALES"
    And the fresh grant snapshot allows its required INSERT grant on "SALES.ORDERS"
    When access authorizes a write to "SALES.ORDERS"
    Then access returns "SCHEMA_ACCESS_DENIED"

  @id:scn~access.client-authorizer-refuses-a-missing-grant~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.client-authorizer~1
  Scenario: Refuse a writer without the required grant
    Given client "orders-service" has schema role "WRITER" for schema "SALES"
    And the fresh grant snapshot denies its required INSERT grant on "SALES.ORDERS"
    When access authorizes a write to "SALES.ORDERS"
    Then access returns "PRIVILEGE_NOT_GRANTED"

  @id:scn~access.client-authorizer-refuses-an-old-grant-snapshot~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.client-authorizer~1
  Scenario: Refuse a request when the grant snapshot is too old
    Given client "orders-service" has schema role "WRITER" for schema "SALES"
    And the grant snapshot is older than its maximum age
    When access authorizes a write to "SALES.ORDERS"
    Then access returns "GRANTS_NOT_KNOWN"

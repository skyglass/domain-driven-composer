@pending
Feature: schema-client-viewer
  An administrator sees which clients the access model declares for a schema,
  with each client's PostgreSQL user, role, and readiness state. The access model
  declares the clients; the gateway only shows them and changes nothing.

  @id:scn~access.schema-client-viewer-lists-the-declared-clients~1
  # Covers: req~schema-client-registry~1
  # Covers: uc~access.schema-client-viewer~1
  Scenario: List the clients the access model declares for a schema
    Given the access model declares these clients:
      | client         | PostgreSQL user  | schema | role   |
      | reports-script | REPORTS_USER | SALES  | READER |
      | orders-service | ORDERS_USER  | SALES  | OWNER  |
      | hr-service     | HR_USER      | HR     | OWNER  |
    When the administrator lists the clients of schema "SALES"
    Then the list shows these clients, and no next page:
      | client         | PostgreSQL user  | role   | readiness state |
      | orders-service | ORDERS_USER  | OWNER  | READY           |
      | reports-script | REPORTS_USER | READER | READY           |

  @id:scn~access.schema-client-viewer-lists-page-by-page~1
  # Covers: req~schema-client-registry~1
  # Covers: uc~access.schema-client-viewer~1
  Scenario: List the clients page by page
    Given the access model declares clients "billing-service", "orders-service", and "reports-script" for schema "SALES"
    When the administrator lists the clients of schema "SALES", 2 per page, until no next page is left
    Then the pages show "billing-service, orders-service" and "reports-script"

  @id:scn~access.schema-client-viewer-shows-a-client-that-postgresql-disagrees-with~1
  # Covers: req~schema-client-registry~1
  # Covers: uc~access.schema-client-viewer~1
  Scenario: Show a client whose PostgreSQL user is missing
    Given the access model declares these clients:
      | client          | PostgreSQL user  | schema | role   |
      | billing-service | BILLING_USER | SALES  | WRITER |
      | orders-service  | ORDERS_USER  | SALES  | OWNER  |
    And PostgreSQL has no user of client "billing-service"
    When the administrator views client "billing-service" of schema "SALES"
    Then the client has role "WRITER" and readiness state "MISMATCH"

  @id:scn~access.schema-client-viewer-refuses-an-undeclared-client~1
  # Covers: req~schema-client-registry~1
  # Covers: uc~access.schema-client-viewer~1
  Scenario Outline: Refuse a client or schema that the access model does not declare
    Given the access model declares these clients:
      | client          | PostgreSQL user  | schema | role   |
      | billing-service | BILLING_USER | SALES  | WRITER |
      | orders-service  | ORDERS_USER  | SALES  | OWNER  |
    When the administrator views client "<client>" of schema "<schema>"
    Then the view is refused as not found with "<reason>"

    Examples:
      | client         | schema  | reason                     |
      | hr-service     | SALES   | SCHEMA_CLIENT_NOT_DECLARED |
      | orders-service | FINANCE | SCHEMA_NOT_DECLARED        |

  @id:scn~access.schema-client-viewer-is-unavailable-without-an-access-model~1
  # Covers: req~schema-client-registry~1
  # Covers: uc~access.schema-client-viewer~1
  Scenario: Answer that the clients are unknown without an access model
    Given the service instance has no access model
    When the administrator lists the clients of schema "SALES"
    Then the listing is refused as unavailable with "ACCESS_MODEL_UNAVAILABLE", to be repeated later

@pending
Feature: statement-policy-changer
  An administrator sets what a client may do in a schema: its statement
  policy, which exists only in the gateway. The access model
  declares the client; the gateway never changes the access model, Keycloak,
  or PostgreSQL. A client without a set policy has the deny-by-default policy.

  @id:scn~access.statement-policy-changer-sets-the-policy-of-a-declared-client~1
  # Covers: req~schema-client-registry~1
  # Covers: uc~access.statement-policy-changer~1
  Scenario: Set the statement policy of a declared client
    Given the access model declares these clients:
      | client         | PostgreSQL user | schema | role   |
      | orders-service | ORDERS_USER | SALES  | WRITER |
    When administrator "ada" sets the statement policy of client "orders-service" for schema "SALES" to allow "JOURNALED_WRITE, READ_ONLY" with mass changes
    Then the statement policy allows "JOURNALED_WRITE, READ_ONLY" with mass changes
    And the statement policy was changed last by "ada"

  @id:scn~access.statement-policy-changer-shows-the-default-of-a-client-without-a-policy~1
  # Covers: req~schema-client-registry~1
  # Covers: uc~access.statement-policy-changer~1
  Scenario: Show the deny-by-default policy of a client without a set policy
    Given the access model declares these clients:
      | client         | PostgreSQL user | schema | role   |
      | orders-service | ORDERS_USER | SALES  | WRITER |
    When the administrator views the statement policy of client "orders-service" for schema "SALES"
    Then the statement policy is the deny-by-default policy, changed by nobody

  @id:scn~access.statement-policy-changer-refuses-a-stale-etag~1
  # Covers: req~schema-client-registry~1
  # Covers: uc~access.statement-policy-changer~1
  Scenario: Refuse a change based on a policy that changed in between
    Given the access model declares these clients:
      | client         | PostgreSQL user | schema | role   |
      | orders-service | ORDERS_USER | SALES  | WRITER |
    And administrator "ada" read the statement policy of client "orders-service" for schema "SALES"
    And administrator "olga" changed it since
    When administrator "ada" sets it to allow "READ_ONLY" without mass changes, with the etag read before
    Then the change is refused with "ETAG_MISMATCH"

  @id:scn~access.statement-policy-changer-refuses-an-undeclared-client~1
  # Covers: req~schema-client-registry~1
  # Covers: uc~access.statement-policy-changer~1
  Scenario Outline: Refuse the policy of a client or schema that the access model does not declare
    Given the access model declares these clients:
      | client         | PostgreSQL user | schema | role   |
      | orders-service | ORDERS_USER | SALES  | WRITER |
    When administrator "ada" sets the statement policy of client "<client>" for schema "<schema>" to allow "READ_ONLY" without mass changes
    Then the change is refused with "<reason>"

    Examples:
      | client          | schema  | reason                     |
      | billing-service | SALES   | SCHEMA_CLIENT_NOT_DECLARED |
      | orders-service  | FINANCE | SCHEMA_NOT_DECLARED        |

  @id:scn~access.statement-policy-changer-leaves-no-partial-policy-after-a-failed-write~1
  # Covers: req~schema-client-registry~1
  # Covers: uc~access.statement-policy-changer~1
  Scenario: Leave no partial policy after a failed write
    Given the access model declares these clients:
      | client         | PostgreSQL user | schema | role   |
      | orders-service | ORDERS_USER | SALES  | WRITER |
    And the configuration database cannot store statement policies
    When administrator "ada" sets the statement policy of client "orders-service" for schema "SALES" to allow "READ_ONLY" with mass changes
    Then the change fails, and the statement policy is still the deny-by-default policy

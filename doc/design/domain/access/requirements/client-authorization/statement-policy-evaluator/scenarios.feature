@pending
Feature: statement-policy-evaluator
  Access evaluates the classified statement against the authenticated
  client's deny-by-default policy before intake accepts it.

  @id:scn~access.statement-policy-evaluator-refuses-a-category-outside-policy~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.statement-policy-evaluator~1
  Scenario: Refuse a statement category outside the client policy
    Given client "orders-service" has the default statement policy
    When access evaluates its "EXTERNAL" statement category
    Then access returns "STATEMENT_CLASS_NOT_ALLOWED"

  @id:scn~access.statement-policy-evaluator-refuses-an-unqualified-mass-change~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.statement-policy-evaluator~1
  Scenario: Refuse an unqualified mass change without permission
    Given client "orders-service" may submit logged writes but not mass changes
    When access evaluates its unqualified update or delete
    Then access returns "MASS_CHANGE_NOT_ALLOWED"

  @id:scn~access.statement-policy-evaluator-applies-the-set-policy-of-a-declared-client~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.statement-policy-evaluator~1
  Scenario: Apply the statement policy set for a declared client
    Given the access model declares client "orders-service" for schema "SALES"
    And the statement policy of client "orders-service" for schema "SALES" allows "EXTERNAL"
    When access evaluates an "EXTERNAL" statement of client "orders-service" in schema "SALES"
    Then access returns "ALLOWED"

  @id:scn~access.statement-policy-evaluator-defaults-a-client-without-a-set-policy~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.statement-policy-evaluator~1
  Scenario: Evaluate a client without a set policy with the deny-by-default policy
    Given the access model declares client "orders-service" for schema "SALES"
    When access evaluates an "EXTERNAL" statement of client "orders-service" in schema "SALES"
    Then access returns "STATEMENT_CLASS_NOT_ALLOWED"

  @id:scn~access.statement-policy-evaluator-ignores-the-policy-of-an-undeclared-client~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.statement-policy-evaluator~1
  Scenario: Ignore the policy of a client that the access model no longer declares
    Given the statement policy of client "orders-service" for schema "SALES" allows "EXTERNAL"
    And the access model no longer declares client "orders-service" for schema "SALES"
    When access evaluates an "EXTERNAL" statement of client "orders-service" in schema "SALES"
    Then access returns "STATEMENT_CLASS_NOT_ALLOWED"

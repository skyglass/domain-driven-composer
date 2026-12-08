@domain
Feature: Aggregate Descriptor
  An aggregate in the domain schema, with exactly one identity and its other domain fields.

  @id:scn~domain-aggregate-descriptor_has-exactly-one-identity~1
  # Covers: dom~aggregate-descriptor~1
  # Needs: at
  Scenario: An Aggregate Has Exactly One Identity
    Given the class "Account" declares the identity "accountId" and the fields "owner, balance"
    When it is described as aggregate "account"
    Then aggregate "account" has the identity "accountId" and the fields "owner, balance"

  @id:scn~domain-aggregate-descriptor_refuses-an-aggregate-without-identity~1
  # Covers: dom~aggregate-descriptor~1
  # Needs: at
  Scenario: An Aggregate Without Identity Is Refused
    Given the class "Account" declares no identity and the fields "owner, balance"
    When it is described as aggregate "account"
    Then the description is refused with error code "E-COMP-1" naming "Account"

  @id:scn~domain-aggregate-descriptor_refuses-an-aggregate-with-two-identities~1
  # Covers: dom~aggregate-descriptor~1
  # Needs: at
  Scenario: An Aggregate With Two Identities Is Refused
    Given the class "Account" declares the identities "accountId, number" and the fields "balance"
    When it is described as aggregate "account"
    Then the description is refused with error code "E-COMP-6" naming "Account"

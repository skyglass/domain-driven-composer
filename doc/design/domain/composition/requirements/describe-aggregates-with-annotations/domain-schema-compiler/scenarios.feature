Feature: domain-schema-compiler
  A developer must be able to describe the aggregates of an application with Java annotations (aggregate, identity, field and its type, command, domain event and its version, the channels of an event) and get a JSON domain schema from the build; a description that cannot be persisted must fail the build with an error that names the class, the member, and what to change.

  @id:scn~composition.domain-schema-compiler-compiles-an-annotated-aggregate-into-a-domain-schema~1
  # Covers: req~describe-aggregates-with-annotations~1
  # Covers: uc~composition.domain-schema-compiler~1
  # Needs: at
  Scenario: Compile an annotated aggregate into a domain schema
    Given the class "Account" is annotated as aggregate "account" with identity "accountId" and field "balance" of type "DECIMAL(12,2)"
    And the record "AccountOpened" is annotated as domain event "AccountOpened" version 1 of aggregate "account" on channel "ledger"
    When the developer builds the application
    Then the domain schema describes aggregate "account" with identity "accountId" and field "balance" of type "DECIMAL(12,2)"
    And it describes event "AccountOpened" version 1 on channel "ledger"

  @id:scn~composition.domain-schema-compiler-refuses-an-aggregate-without-identity~1
  # Covers: req~describe-aggregates-with-annotations~1
  # Covers: uc~composition.domain-schema-compiler~1
  # Needs: at
  Scenario: Refuse an aggregate without identity
    Given the class "Account" is annotated as aggregate "account" without an identity
    When the developer builds the application
    Then the build fails with an error that names "Account" and asks for one field annotated as identity

  @id:scn~composition.domain-schema-compiler-refuses-an-unsupported-field-type~1
  # Covers: req~describe-aggregates-with-annotations~1
  # Covers: uc~composition.domain-schema-compiler~1
  # Needs: at
  Scenario: Refuse a field type that the database plugin cannot store
    Given the aggregate "account" has field "notes" of a Java type the dialect cannot map
    When the developer builds the application
    Then the build fails with an error that names "Account.notes", its type, and the supported domain types

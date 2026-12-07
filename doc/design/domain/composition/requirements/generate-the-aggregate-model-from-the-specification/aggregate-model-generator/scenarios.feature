@pending
Feature: aggregate-model-generator
  The build must generate the annotated aggregate model from the domain specification of a bounded context: from the commands of its model (each with its actor, aggregate, events, and failures) and the types of its glossary, it generates the command and event records and an abstract aggregate base with its identity, its command handlers, and its event-sourcing handlers; the developer writes the business logic in a subclass that a regeneration never overwrites, and a command whose events or aggregate are not specified fails the build.

  @id:scn~composition.aggregate-model-generator-generates-commands-events-and-an-aggregate-base~1
  # Covers: req~generate-the-aggregate-model-from-the-specification~1
  # Covers: uc~composition.aggregate-model-generator~1
  Scenario: Generate commands, events, and an aggregate base
    Given the model of context "accounts" specifies command "OpenAccount" with "accountId" and "balance" that creates aggregate "Account" and records "AccountOpened"
    When the developer builds the application
    Then the record "OpenAccount" is generated with target aggregate identity "accountId"
    And the record "AccountOpened" is generated as domain event version 1
    And the class "AccountBase" is generated with a command handler for "OpenAccount" and an event-sourcing handler for "AccountOpened"

  @id:scn~composition.aggregate-model-generator-keeps-the-developers-business-logic~1
  # Covers: req~generate-the-aggregate-model-from-the-specification~1
  # Covers: uc~composition.aggregate-model-generator~1
  Scenario: Keep the developer's business logic
    Given the developer wrote the command handler of "OpenAccount" in "Account extends AccountBase"
    When the model gains command "FreezeAccount" and the developer builds again
    Then "AccountBase" gains the handler of "FreezeAccount", and "Account" is unchanged

  @id:scn~composition.aggregate-model-generator-refuses-a-command-without-events~1
  # Covers: req~generate-the-aggregate-model-from-the-specification~1
  # Covers: uc~composition.aggregate-model-generator~1
  Scenario: Refuse a command without events
    Given the model specifies command "CloseAccount" without the events it records
    When the developer builds the application
    Then the build fails with an error that names "CloseAccount" and asks for its events

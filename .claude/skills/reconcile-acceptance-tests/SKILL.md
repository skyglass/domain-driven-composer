---
name: reconcile-acceptance-tests
description: Reconcile the Cucumber acceptance tests (UseCaseAcceptanceTest glue, UseCaseFixture, steps) with the reconciled scenarios and domain model, red first, then implement against them until green - for feature, bug-fix, and refactoring pull requests. Use in steps 3 and 4 of the reconciliation sequence of implement-issue, when the user says "reconcile acceptance tests", and before writing or changing acceptance glue.
---

# Reconcile the acceptance tests, red first

Step 3 of the reconciliation sequence (`implement-issue`, "Reconciliation sequence"). An acceptance test is executable
evidence for three sources together, and for none of them alone:

* the scenario (`scenarios.feature`): the observable example;
* `use_cases.md`: the actor, the public boundary (the `<UseCase>UseCase`), and its outcome;
* `model.md` and `glossary.md`: the legal vocabulary, states, invariants, and refusals.

Test setup, stand-ins, and HTTP mechanics never redefine the domain (ADR-14, ADR-7, ADR-15).

> **Domain classes (ADR-41):** a domain class that holds a business rule (a decision, a derived value, a validity, a
> state transition) is specified by a dom item, `dom~<domain-class>~1` in
> `doc/design/domain/<context>/domain/<domain_class>.md`, with one scenario per rule in `<domain_class>.feature` beside
> it, proven by `<DomainClass>DomainAcceptanceTest` in the class's own test package, on domain objects, without Spring;
> follow `specify-domain-classes`. A rule a client sees through a use case keeps its use-case scenario too, and unit tests
> stay for technical details.


**Test levels (ADR-97, `doc/design/testing_strategy.md`).** Pick the level from the trace item: a `dom` rule runs
`@domain` with `AggregateScenario` (ADR-96); a use case `@integration` on the shared PostgreSQL; behavior across the
gateway `@component`; a process end to end. Give a scenario every level tag that adds proof, and let each level's
runner bind its own glue. Grow each issue's Rewind Bank slice first (its `## Demo Slice`).

## Where everything lives

```text
doc/design/domain/<context>/requirements/<requirement>/<use-case>/scenarios.feature   the scenarios, with their trace tags
ddc-gateway/src/test/java/io/github/skyglass/ddc/gateway/bdd/                     global fixtures (CucumberHooks, ScenarioFixtureFiles)
    <context>/                                  fixtures and steps shared by the context's use cases
        <requirement>/                          fixtures and steps shared by the requirement's use cases
            <usecase>/
                <UseCase>UseCaseAcceptanceTest.java   @When glue: calls the use case (or its endpoint) once; at markers
                <UseCase>UseCaseFixture.java          scenario state, implements AcceptanceFixture, registered in CucumberSpringConfiguration
                <UseCase>Steps.java                   @Given and @Then steps of this use case only
```

`<UseCase>` is the use-case folder in PascalCase (`view-schema-clients` → `ViewSchemaClients`); the package folders
leave the hyphens out (`schemaclientregistry/viewschemaclients`), as ADR-50 requires and `AcceptanceTestLayoutTest`
checks. A class used by several use cases goes to their nearest common parent package, never into a sibling.

**Files that production adapters read** are rendered from a template the fixture declares inline, as a Java text
block next to the code that fills it (ADR-50): `access-model.json` for `JsonAccessModelFile` (`AccessModelFixture`),
`<TABLE>.csv` catalog tables for `JdbcGrantReader` (`CatalogFiles`), `build-info.properties` for
`BuildInfoProductVersionReader`; `ScenarioFixtureFiles.write(path, template)` writes the file when the adapter reads it,
so production code decides and no fixture hands a use case a prepared answer. Templates: `{{name}}`, and
`repeat <table> joined by <separator>` ... `end repeat` once per row the `Given` steps add
(`ScenarioFixtureFiles.table(...)`), from Gherkin tables or step parameters. A stand-in that is not a production adapter
holds its data in Java, without a file. Expected results never go into a template; they stay in `@Then` steps. Call the
phases **Given inputs** (Gherkin parameters and tables), **scenario state** (the fixture, and the files it renders),
**When invocation** (one public-boundary call), and **Then assertions** (documented outcome). `GatewayCucumberIT`
runs every feature under `doc/design/domain` with the glue of `io.github.skyglass.ddc.gateway.bdd` against the Spring Boot
application.

| Concern | How the gateway does it |
|---|---|
| One test per scenario | Cucumber runs each scenario; there is no second copy of it in Java, JSON, or another feature file |
| Marker that binds evidence to a scenario | `# Needs: at` under the scenario's `@id:` tag, and `// [at -> scn~<id>~<rev>]` directly above the `@When` method the scenario runs in its `<UseCase>UseCaseAcceptanceTest`; never a marker in the feature file (ADR-8) |
| Binding of a step to code | Cucumber glue: one `@Given`/`@When`/`@Then` method per step phrase |
| Validation of the bindings | OpenFastTrace (`./mvnw verify`): every `scn~` needs its `at`; `UseCaseArchitectureTest`: every use case has its `UseCaseAcceptanceTest` and `UseCaseFixture`, and every public use-case method is called by a `@When`; `SpecificationLayoutTest`: folders, one requirement and one use case per scenario, `at` markers only on `@When` steps of acceptance tests |
| Resource state of a scenario | The fixture, reset before each scenario by `CucumberHooks`; files a production adapter reads are rendered from the fixture's inline template; `AcceptanceTestLayoutTest`: the acceptance test and fixture in the package of the scenario folder (ADR-50) |
| Not implemented yet | `@pending` on the feature or scenario: `test.excludeTags` leaves it out of every build |
| Assertions | JUnit 5 `assertAll`/`assertEquals` in `@Then` steps |

## Read first

For each selected use case: the global and the context's `glossary.md`, `model.md`, `use_cases.md`, the requirement
(`requirement.md`), its `scenarios.feature`, the existing `<UseCase>UseCaseAcceptanceTest`, `<UseCase>UseCaseFixture`,
and steps, the use case's public API (`<UseCase>UseCase`, and the endpoint's HTTP interface in `ddc-client`), and
the production code behind it.

## Build the mapping first

| Scenario ID | Requirement | Use case | Public boundary | Glue |
|---|---|---|---|---|
| `scn~...` | `req~...` (its `# Covers`) | `uc~...` (its folder) | `<UseCase>UseCase.<method>`, or its REST endpoint for HTTP answers | `@When` method of `<UseCase>UseCaseAcceptanceTest` |

Preserve every `scn~`, `req~`, and `uc~` ID; reconcile a named ID with `.agents/skills/reconcile-oft-trace-items/SKILL.md`
before changing it.

Each row's requirement and use case are the same for every scenario of one `scenarios.feature`, and the use case serves
no other requirement (`implement-issue`, "Requirements, use cases, and scenario groups"): a scenario whose `When` needs a
second use case, or a use case that already serves another requirement, goes back to step 1 before any glue is written.

## Red first, with Cucumber

An acceptance test is written before its use case, and seen failing, but **red stays local**: a commit carries only
green scenarios, or `@pending` ones (the pre-push hook and `scripts/local-ci.sh` run every scenario that is not
`@pending`).

1. **Scenario ready:** the scenario is reconciled with the backlog issue and the domain model (steps 1 and 2). Remove
   `@pending` from it (or from the feature), add `# Needs: at`, and put `// [at -> scn~...]` above the scenario's `@When` method.
2. **Glue that compiles without the code:** Java cannot call a use case, method, or record that does not exist yet, and a
   compile error is no red test. So write the fixture and the step methods first, and let each step whose boundary does
   not exist yet throw Cucumber's `PendingException` with the reason:

   ```java
   @When("the administrator lists the clients of schema {string}")
   public void theAdministratorListsTheClientsOfSchema(final String schema) {
       throw new io.cucumber.java.PendingException("missing boundary: SchemaClientViewerUseCase.list");
   }
   ```

   A step phrase with no glue at all is `UNDEFINED`: Cucumber prints a snippet for it, which is the starting point of the
   step method. Never use `@Disabled`, an empty step, or an assertion that cannot fail to make a scenario look done.
3. **See it red:** run only this scenario, with `pending` removed from the excluded tags. Cucumber runs strictly, so a
   pending or undefined step fails the scenario; it must end failed (or, for the engine, not passed) for the stated
   reason, never passed:

   ```shell
   source scripts/testcontainers-env.sh
   ./mvnw verify --projects ddc-gateway -am -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false \
       -Dit.test=GatewayCucumberIT -Dtest.excludeTags=sqlglot,Slow,Benchmark \
       -Dcucumber.filter.name='^List the clients the access model declares for a schema$'
   ```

   A scenario that passes before the code exists proves nothing: fix its `@Then` first.
4. **Implement** the use case, its domain rules, and the fixture's real wiring (step 4, `implement-issue`), replace each
   `PendingException` with the call of the public boundary, and run the same command until the scenario is green for the
   right reason: its `@Then` assertions pass.
5. **Commit only green**, or put `@pending` back (with no `at` tag and no `# Needs: at`) if the work stops before the scenario is green.

For a bug, first add or revise the scenario that reproduces it and see it red, then fix the code. Never weaken, skip, or
delete a failing assertion to get green.

For a refactoring, run the affected scenarios before it and keep every scenario, its data, and its `@Then` assertions as
the behavior contract; run them again after it, and they must be green without any change to the scenarios.

## Green phase: implement against the contract

Step 4 of the reconciliation sequence (`implement-issue`), with `sync-domain-model`, `design-domain-architecture`, and
`design-rest-endpoint`:

| Pull request | Steps |
|---|---|
| Feature | Keep the red contract unchanged; implement the public boundary (use case, endpoint, API model), the domain rules, the adapters, and the response mapping; run the affected scenarios until they are green; add focused unit tests for the logic behind the boundary; then the checks of the table "Which checks to run when" (`doc/developer_guide.md`) |
| Bug fix | Start from the red regression scenario and keep its data and assertions; fix the behavior; run the scenario until it is green, then the related unit tests and the trace |
| Refactoring | Keep the scenarios as the contract; change the code behind the boundary; run the affected scenarios, the unit tests, and the trace |

Criteria that call the same endpoint share one response type in `ddc-model`; a scenario never gets a response
shape of its own. Report the public behavior, the production changes, and the validation results.

## Glue rules that the build enforces

`UseCaseArchitectureTest` (ADR-14, ADR-7) fails when they are broken:

* every public method of the use case is called **directly** by some `@When` method of `<UseCase>UseCaseAcceptanceTest`,
  not through a private helper of the glue;
* `@Given` and `@Then` steps never depend on the use case: they set up and observe state through the fixture, whose
  methods may call the use case (for example `fixture.read(...)`, `fixture.current()`);
* a fixture name ends in `UseCaseFixture`, or it is a general fixture of a context (such as `AccessModelFixture`) that no
  use-case fixture is depended on by; every fixture implements `AcceptanceFixture` and is registered in
  `CucumberSpringConfiguration`.

## Pitfalls found in practice (maintainer, 2026-12-14)

* **Cucumber ignores the keyword:** a `Then` step whose text matches a `Given` step runs the `Given` and sets state
  instead of checking it. Give every check its own wording, never a setup step's.
* **Metric tags are lower case,** like every other metric's tag values (`committed`, `partly_committed`).
* **One repository per aggregate:** data that belongs to an aggregate, such as a run's batch statistics, is recorded
  through that aggregate's repository, never a second one.
* **An ADR's evidence is unit tests:** an IT carries no tag to an ADR, and each domain specification has its `[impl]`
  tag on the class method that implements it.

## Ask before deciding for the product

Pause and ask the user when the contract needs a product or API decision: which scenario governs, what starting state
the fixture builds, which endpoint and response shape, which refusal reason. Resume with the approved decision, and never
let glue or code silently decide it.

## Preconditions and postconditions

A scenario of domain business logic asserts both (maintainer, 2026-12-05): its `Given` steps build the starting state and check it
(the precondition holds before the `When`), and its `Then` steps check every postcondition, including what must stay
unchanged; a scenario that only checks the result of the action is incomplete. A scenario of a transactional use case
also checks that all its changes are committed together, and its refusal that none is stored (one use case, one
transaction, ADR-43). The level of the acceptance test (a unit acceptance test on domain objects, an integration
acceptance test of one use case, or a component acceptance test of a domain process with several use cases) is chosen per
rule as `implement-issue`, "Every test has a job", says; one use case per scenario, so a failure names what broke.

## Translate the scenario phases

| Phase | Glue responsibility |
|---|---|
| Given | Build a legal starting state through the fixture, as the domain model allows it (rows of the fixture's template tables, a dictionary that lacks one user); never enforce an invariant or replay an earlier When/Then |
| When | Call the public boundary exactly once: the `<UseCase>UseCase` method, or the endpoint through `MockMvc` with a role token (`RoleTokens`) when the HTTP answer is the outcome; keep a categorized refusal (`CategorizedError`) in the fixture instead of letting it escape |
| Then | Assert only the documented outcome, state, or refusal reason; never a call count, private type, or cache state |

Fixtures are reset before each scenario (`CucumberHooks`), so scenarios share no state and run in any order; use unique
data, a controlled clock, Awaitility instead of sleeping, and no shared mutable globals (`implement-issue`, "Integration
tests: realistic, but fast").

## Reconcile with the domain documents

| Source | Obligation of the glue |
|---|---|
| Glossary and actors | Step phrases use the actor and terms exactly; no test-only synonym |
| `model.md` | Given builds legal aggregates and values; Then reads public values, never private state |
| Invariants | Each valid and refused branch is a scenario through the public boundary; the fixture does not reimplement the rule |
| `use_cases.md` | The When calls the declared use case; every public method of it is called by some `@When` |
| Error catalog | A Then asserts only reasons of `ErrorReason` and `doc/user-guide/statement-intake/errors.md`, with their status and retryability |

When the reconciliation changes a term, rule, use case, or scenario wording, run `reconcile-domain-model` again; when it
changes a boundary, actor, or relationship shown in a diagram, also `reconcile-diagrams`.

## Handoff

Report the scenario-to-use-case-to-glue mapping, which scenarios were seen red and why, which are green, the command used,
the scenarios left `@pending`, and any contract gap handed to a backlog issue.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.

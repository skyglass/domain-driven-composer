---
name: implement-issue
description: Implement a backlog issue from doc/backlog/, keep OpenFastTrace evidence complete, run ./mvnw verify, and finish by moving the changeset to doc/changesets/<version>/ under its actual GitHub issue number and recording it in doc/changes/changes_<version>.md. Use when the user asks to implement an issue/changeset.
argument-hint: "<backlog number or slug> [GitHub issue number or link]"
---

# Implement an issue through its changeset

Releases follow ADR-3: every issue has a changeset, and every implemented
issue gets a line in `doc/changes/changes_<version>.md`, the release notes of
the current `revision` (see the `release` skill). Folder layout and numbering
are covered by the `manage-issues` skill.

## Start and finish

Start from the facts: run `scripts/workflow-state.py` and use its JSON
(branch, issue and changeset, open tasks, planning audit, acceptance
evidence, previous merge, next backlog issue, recommendation) instead of
working the state out by reading (ADR-11). When this skill's request and
the recommendation disagree, say so before acting. Finish with the workflow
handoff of `doc/developer_guide.md` ("Workflow handoff").

## Steps

**Reference project:** Synchronize the backlog plan with the reference project's implemented issues first (`follow-the-reference-project`), and answer
design questions from its implementation before asking the maintainer.

1. Find the changeset in `doc/backlog/` by backlog number or slug (the
   lowest number is the next issue). Check that every issue under Dependencies is done; if
   not, list the missing ones and ask whether to continue.
2. Read the changeset and every document it references. Rediscover the actor
   outcome, actual process, vocabulary, assumptions, and failure paths before
   changing the design. Compare the current code and documents with the
   intended bounded-context, aggregate, invariant, event, data, and API
   boundaries; distinguish an unresolved finding from a refactoring with a
   safe path. Update the
   changeset first if scope or tasks changed. A general technical or design
   decision made while implementing gets its own ADR or constraint with a
   trace ID in the same change, and its code-checkable rules an ArchUnit
   test (`enforce-architecture-rules`) or a build check (`AGENTS.md`,
   "Traceable decisions").

   **Security, before any code:** answer the nine documents of the security assessment for the change, and record each
   new threat with the decision that mitigates it (`maintain-security-requirements`).

   **Planning audit gate (ADR-12), before any code:** write the
   changeset's `## Planning Audit` in the format of
   `doc/developer_guide.md` ("Workflow handoff"): `Overall:`, `Sources
   read:` (every guideline and design document actually read, `AGENTS.md`
   first), and one row per gate (`acceptance-criteria-traced`,
   `trace-targets-exist`, `dependencies-done`, `open-questions-resolved`
   are REQUIRED; `scope-stays-in-bounds`, `failure-paths-tested`, `events-stay-the-source-of-truth`,
   `built-as-the-gateways-own-client`, `contract-derived-before-code`, and, for an OS-1 issue,
   `scales-without-architecture-change` are FLAG; for an
   OS-2 issue also `quality-goals-reachable`, from `question-the-architecture-against-the-quality-goals`).
   Reuse what the Socratic review of `merge-current-pr` step 4 already
   recorded. Before publishing the verdict, check each finding against the
   changeset, the trace, and the sources once more, and drop the ones you
   cannot support. Report only exceptions: at most three REQUIRED failures
   and two FLAGs, each with its fix target. Wait for the user's approval
   before fixing; after the fix, audit again and report only what changed.
   Start step 3 only at `Overall: PASS`; `Overall` must agree with the rows.
3. Promote the trace items the changeset names from `proposed` to `draft`
   and add their evidence needs on `dsn` items (`Needs: utest` and/or
   `itest`, plus `impl` only where production code carries the decision,
   never as a placeholder), which keep their `Covers` and any `dsn` or `thrt` need of what covers them (ADR-166); `# Needs: at` on scenarios; remove `@pending` from features).
   Choose the test kinds as in "Choosing unit or integration tests" below.
   Before changing a named trace target, apply
   `.agents/skills/reconcile-oft-trace-items/SKILL.md`: a missing explicit ID
   is a proposed-item gap, never permission to substitute a similar item.
4. Name every new endpoint, field, property, glossary term, entity,
   event, scenario, diagram node, trace item, type, method, and test with
   the `naming` skill (ADR-23).
5. Run the reconciliation sequence below, then implement as a dependency-closed, reversible slice: characterize unclear
   existing behaviour before changing it, write the revised scenario before
   new behaviour, and keep the code compiling, tested, and integrable between
   steps. For an expand-and-contract bridge, document its owner, compatibility
   rule, removal condition, and the issue that removes it. Implement with
   `[impl -> ...]`, `[utest -> ...]`, and `[itest -> ...]`
   tags next to the narrowest method or test. Check every acceptance
   criterion against a test, not only the ticked tasks.
   Place every class with the `design-domain-architecture` skill (ADR-20, ADR-21), and shape every
   endpoint with the `design-rest-endpoint` skill (ADR-25, ADR-26).
   Keep the domain model in step with the code in the same commit, with the
   `sync-domain-model` skill: switch implemented elements in the context's Code
   Mapping table to `IMPLEMENTED`, and put new domain rules in the aggregate or a
   domain service, not in the use case (ADR-19).
6. **Check by the table "Which checks to run when" of `doc/developer_guide.md`, nothing else:** while implementing,
   run only the new or changed tests; before the merge, the scoped check (`scripts/local-ci.sh --affected`), once, and Sonar only in the final pre-merge
   check;
   after a failed step, see every finding on the same build, fix them all in one round, and run the targeted recheck,
   never the whole scoped check again. `Slow` tests run only when the user asks. A check passes only with the evidence
   the table names (tests, classes, packages, and files counted above 0, a fresh build).
   * **Time budget (`AGENTS.md`):** the scoped check about 7 minutes; at 10 or more, warn the user with the measured
     time, the slowest steps and tests, and suggested actions, and shorten the runs only after the user confirms; runs
     with `Slow` tests up to 30 minutes, with the same warning above it.
   * **Before the check:** after dependency or module changes, update `parent/pom.xml`, run
     `scripts/project-files.py generate-poms` after a module change, and `scripts/project-files.py dependency-updates`
     for the `## Dependency Updates` of the changes file (ADR-3).
   * **Docker and Testcontainers:** never run two Maven or Testcontainers runs at once. Restart Docker only after a
     Testcontainers port failure (connection refused, TLS handshake, non-TLS response): wait for Maven to exit, clean the
     test containers, restart Docker, and rerun only the failed test; never mask it in application code.
   * **Warnings:** never ignore one; investigate, fix, and report its source and fix; add it to an allowed list only
     after the user confirms that exact warning and reason.
   * **Afterwards:** clean up with the `manage-test-docker` skill.
7. Tick the completed tasks in the changeset, and record its
   `## Acceptance Evidence` (ADR-13): one row per acceptance criterion,
   naming the test, trace tag, build check, or command with its result, and
   `Verified` only when that evidence exists and passed. A `Failed` or
   `Unknown` row means the issue is not done.
8. **Always finish with `manage-issues` "complete"**: it moves the changeset
   to `doc/changesets/<version>/<GitHub NNN>-<slug>.md` under the actual
   GitHub issue number (other backlog files are never renumbered), adds `* GH-<N>: <title>` to
   `doc/changes/changes_<version>.md` in the section for the issue's label, and
   updates `PLAN.md`. Use the GitHub number or link the user gave; if there
   is none, ask for it now. An issue is not done until this step is complete.
9. Before each commit, run the `product-discovery` review of the staged change and apply its in-scope findings; ask the
   user about the ones that change scope or published behavior. Commit or open a pull request only when the user asks; the PR body says
   `Closes #<N>`. After opening or updating a pull request, check its build,
   fix every failure until all checks are green, and fix the warnings of
   the green run (`create-pr-for-backlog-issue`, "Check the PR build"). "create pr for backlog issue N" runs the whole flow
   through the `create-pr-for-backlog-issue` skill, and "create backlog
   issue and pr described by -- ..." through `create-backlog-issue-and-pr`;
   both use the branch `issue<N>`.

> **Domain classes (ADR-41):** a domain class that holds a business rule (a decision, a derived value, a validity, a
> state transition) is specified by a dom item, `dom~<domain-class>~1` in
> `doc/design/domain/<context>/domain/<domain_class>.md`, with one scenario per rule in `<domain_class>.feature` beside
> it, proven by `<DomainClass>DomainAcceptanceTest` in the class's own test package, on domain objects, without Spring;
> follow `specify-domain-classes`. A rule a client sees through a use case keeps its use-case scenario too, and unit tests
> stay for technical details.

## Derive the code from its contract

Reason first, then generate (maintainer, 2026-12-11, after Dijkstra's *A Discipline of Programming*). Before writing a
handler, use case, or lifecycle, write its contract into the changeset's design, and derive the code and the tests from
it, never the other way round:

1. **Contract:** the precondition and the postcondition, in the domain's words.
2. **Invariants:** what holds before and after every step; the domain class's `dom` item names them (ADR-41).
3. **Transitions:** the permitted state transitions, and the refused ones with their error codes.
4. **Interruption:** for each point where the execution can stop (before sending, after sending, after the commit but
   before the answer), the states the world can be in, and what a restart does. A lost answer does not mean the work
   did not happen; a disconnected process is not necessarily a stopped one; a retry is not a recovery; a restart is
   allowed only when the previous execution can no longer act, and otherwise is refused (ADR-201).

A passing test shows one example; the contract is what the tests sample. Each invariant and each interruption point gets
a test, and the planning audit's gate `contract-derived-before-code` checks the contract before any code.

## Build as a client of the gateway (ADR-77, ADR-95)

Every issue builds the gateway the way a client application is built with it, from specification to deployment:

1. Specify the issue's aggregates and their commands, events, and failures in the module's `model.md`, and its rules
   as scenarios.
2. Let the composer generate the model, the repositories, and the tables in the configuration database.
3. Write only the business logic in the aggregate subclasses.
4. Deploy with the generated migrations.

Every state, every lifecycle, and every dead letter is event-sourced (`design-domain-architecture`, "Build it as a
client of the gateway would"). Every lifecycle the issue adds has two tests (`write-integration-and-end-to-end-tests`,
"Prove time travel and replay"):

* a test that travels back in time (`replay(id, upTo)` equals the state that was valid then);
* a test that replays after a correction or a retry.

The planning audit's gate `built-as-the-gateways-own-client` checks this before any code.

## Reconciliation sequence

Every feature and bug fix reconciles its artifacts in this order, each step against the ones before it. A later step that
finds a gap goes back to the step that owns the artifact, instead of making two artifacts silently disagree.

| Step | Reconcile | With | Skill |
|---|---|---|---|
| 1 | the acceptance scenarios (`scenarios.feature`, still `@pending`) | the backlog issue's description, acceptance criteria, and tasks: every criterion has a scenario, every scenario serves a criterion or a design reference, and nothing a later issue owns; every scenario group is one requirement and one use case ("Requirements, use cases, and scenario groups") | this skill, steps 2 and 3 |
| 2 | the domain model (glossary, `model.md`, entity relationships, use cases, processes), then its diagrams | the reconciled scenarios | `reconcile-domain-model` with `derive-the-domain-model-from-acceptance-criteria`, then `reconcile-diagrams` |
| 3 | the acceptance tests (Cucumber glue and fixtures), red first | the reconciled scenarios and domain model | `reconcile-acceptance-tests` |
| 4 | the code (use case, domain rules, ports, adapters, controller, Code Mapping) | the scenarios, the domain model, and the acceptance tests, until every scenario is green | `reconcile-acceptance-tests` ("Green phase"), `sync-domain-model`, `design-domain-architecture`, `design-rest-endpoint`; for a stored element, steps 2 to 5 of `regenerate-the-domain-model` (annotate, compile the schema, generate the tables, upgrade a deployed model) |

Step 1 changes the changeset when the scenarios show that a criterion or task is missing, vague, or belongs to another
issue (with the user's confirmation, as for any scope change). The red acceptance tests of step 3 stay local; a commit
carries only green or `@pending` scenarios. Each step reports its result or its open questions before the next one
starts.

**Change scope by kind of pull request.** A pull request changes only the artifacts of its kind; anything else is a
scope change for the user to confirm:

| Kind | May change | Workflow |
|---|---|---|
| Feature | requirement, glossary, domain model and diagrams, use cases and processes, scenarios; acceptance glue and fixtures; API model, client interface, use case, domain, adapters, unit tests; trace tags; ADRs it decides | the four steps above |
| Bug fix | the regression scenario and its glue; the code and unit tests the fix needs; trace tags | the four steps, starting from the red regression scenario |
| Refactoring | code and unit tests behind unchanged scenarios; ADRs and Code Mapping when a structure moves | step 4 only, scenarios green before and after (`reconcile-acceptance-tests`) |
| Security | the affected code or dependency, its scenarios or tests, `.grype.yaml` with its reason, security documentation | green scenarios first; Grype and the review of `.grype.yaml` |
| Release | changes file, version, release configuration | the `release` skill, only when the user asks |
| Documentation | the affected Markdown and its links | the documentation-only check of `create-pr-for-backlog-issue` ("Check the PR build", step 8) |

## Communicate through OpenFastTrace

Traceability is reader-facing documentation, not metadata added at the end.
For every new or changed trace item, apply the project communication rules:

* Start with the reader's outcome: a requirement states the user-visible need;
  an ADR states the decision and its scope; a scenario shows one concrete
  example; an implementation or test tag identifies the narrowest evidence.
  Keep design rationale and test mechanics out of the requirement or scenario
  when a linked ADR or test is the right level of detail.
* Give each stable ID one purpose and use its glossary wording consistently.
  Preserve an ID while its meaning is unchanged; create a new version only
  when the promised meaning changes. A trace item must not hide several
  unrelated claims behind one broad identifier.
* Make each relationship legible in prose and direction: `Covers` connects a
  more detailed item to the need or decision it satisfies; `Needs` names
  absent proof; `[impl ->]`, `[utest ->]`, and `[itest ->]` identify the exact
  method or test that proves the item. Place tags next to that evidence, not
  on a class or test suite that only happens to contain it.
* Use simple language, define unfamiliar acronyms, and provide examples in
  Gherkin. State assumptions, preconditions, failure result, and material
  non-scope where they prevent a wrong reading. A scenario illustrates the
  requirement; it does not overclaim behaviour it does not exercise.
* Link consequential claims to their evidence and disclose uncertainty,
  source limitations, alternatives, and residual risk in the ADR, experiment,
  or review record. A passing trace relationship proves coverage, not that a
  design has no trade-offs.

Keep the trace graph product-centred and DRY. A backlog issue and a changeset
record delivery history, while the requirement, ADR, domain model, scenario,
and test remain the canonical product knowledge that later work updates and
links. Do not duplicate an existing requirement or trace item to make a new
issue look self-contained; link it and add only the changed or additional
meaning. Create a versioned snapshot only when its historic state must remain
auditable.

Seek early feedback on a proposed requirement, assumption, scenario, or ADR
before implementing a wide slice. Mark it `proposed` or `@pending` until its
meaning and evidence are ready; move future ideas to the backlog or open
issues rather than creating speculative trace obligations. Split a large
change into independently reviewable scenarios and decisions, and preserve
enough context that another contributor can continue the trace chain.

## Requirements, use cases, and scenario groups

A requirement says what the business needs; a use case is the one job that meets it; the scenarios are the examples of
that job (maintainer, 2026-12-06):

* **One group, one requirement, one use case:** a `scenarios.feature` file is one group, in
  `doc/design/domain/<context>/requirements/<requirement>/<use-case>/`, and every scenario in it covers exactly that
  requirement and that use case (`# Covers: req~...` and `# Covers: uc~...`), nothing else.
* **Different requirements have different use cases, even behind the same endpoint:** a use case serves one requirement.
  When one endpoint, protocol command, job, or event serves two requirements, it runs two use cases, each named as the
  role that delivers its requirement, `<object> <agent noun>` (ADR-23: `protocol-login-admitter` for
  `log-in-through-postgresql-wire-protocol`, `client-session-opener` for `open-client-sessions-with-their-own-login`), never
  after the endpoint or a shared service. A requirement needs a
  second use case only for a second, distinct job, with its own group.
* **A requirement belongs to its context:** a criterion whose behavior spans two contexts becomes one requirement and one
  use case in each, each with its own group; the chain across the contexts is an end-to-end scenario
  (`maintain-end-to-end-scenarios`), never one scenario covering both.
* **Each use case is complete:** its `uc~` item in the context's `use_cases.md` (with its business process and actor),
  its process step, its Code Mapping row, its `<UseCase>UseCase` class, and its glue in
  `bdd/<context>/<requirement>/<usecase>/`.
* **Several use cases at one entry point:** a protocol session, scheduler, or event listener calls them in turn, at most
  one of them transactional (ADR-43). How a REST endpoint that serves two requirements maps its two use cases, given
  ADR-21's one use case per endpoint, is the maintainer's decision; ask before such an endpoint is designed.
* An architecture check refuses a use case filed under two requirements.

## Traceable Specification by Example

This project combines three practices; together we call them **Traceable
Specification by Example**, and their artifacts **living, traceable
specifications**. It is how "Spec-Driven Development" (`AGENTS.md`) works
here:

* **Specification by Example / BDD:** the behavior of each use case is
  specified as concrete Gherkin scenarios in its bounded context
  (`doc/design/domain/<context>/requirements/<requirement>/<use-case>/scenarios.feature`,
  filed under the requirement of its first `# Covers:`, ADR-9), in the context's
  ubiquitous language, written before the code. The examples are the
  specification.
* **Domain model (DDD):** each bounded context's `model.md`,
  `glossary.md`, `entity_model_relationship.md`, and `use_cases.md` hold
  its aggregates, invariants, lifecycles, events, language, entities, and
  use cases; an implementation keeps them current and adds new terms there
  (`doc/design/domain/README.md`).
* **Executable specifications, living documentation:** Cucumber runs the
  same scenarios as acceptance tests (`GatewayCucumberIT`, ADR-7), so
  the documentation cannot drift from the behavior: a wrong document is a
  failing build.
* **Requirements traceability (OpenFastTrace):** every scenario is a trace
  item (`@id:scn~...`, `# Covers: req~...`, ADR-8), and its acceptance test
  carries `[at -> scn~...]` above the `@When` step method the scenario runs, never in the feature file.
  `./mvnw verify` fails when a requirement has
  no scenario, a scenario has no test, or a test traces something
  that does not exist.

What the combination adds over each part alone: Cucumber proves that the
specified examples work; OpenFastTrace proves that every requirement has
specified examples and every example is tested. In an issue this means:
write or revise the requirement and its scenarios first, remove `@pending`
and add `# Needs: at` when the use case is implemented, write the glue
in `<UseCase>UseCaseAcceptanceTest` with an `[at -> scn~...]` tag per scenario on its `@When` method, and let `./mvnw verify`
confirm both the behavior and the trace.

## Plan the tests before the first run

Before any test runs (`implement-issue` step 5, and again in the pre-merge check of `merge-current-pr`), list the new and
changed classes and decide each one's tests, so that the tests cover at least 95% of the new functionality from the
start; predict it from the list, do not measure it (maintainer, 2026-12-05):

| Class | Tests |
|---|---|
| A domain class with a business rule (value object, entity, aggregate, domain service, event) | its unit acceptance test (`dom~` item, `<DomainClass>DomainAcceptanceTest`, `specify-domain-classes`), plus technical unit tests only for technical details |
| A use case | its integration acceptance test (`scn~` scenarios of its `req~` requirement, `<UseCase>UseCaseAcceptanceTest`) |
| A domain process of several use cases in one context | a component test (see "Every test has a job") |
| An adapter (PostgreSQL, Keycloak, wire protocol, HTTP, journal) | an integration test against the real system; technical unit tests for its own logic, with a stand-in in the test's JVM (as `FakeDatabase` or a Keycloak stand-in) where the real system is too slow or cannot show a case, and mocks only for the other components; a contract test for every stand-in it relies on |
| Wiring (configuration classes) | direct calls of its bean methods in a technical unit test, plus the application start test when it changes the context |

### Every test has a job (maintainer, 2026-12-05)

Two families of tests. Acceptance tests prove business behavior at the business level; technical tests prove
implementation details and infrastructure boundaries at the technical level. Business rules stay independent of
infrastructure, so each test needs only what its claim needs.

| Family | Kind | Proves | Runs on | Here |
|---|---|---|---|---|
| Acceptance | Unit acceptance test | one business rule of the domain model | domain objects only: no database, no HTTP, no network, no Spring | `<domain_class>.feature`, `<DomainClass>DomainAcceptanceTest` (`specify-domain-classes`, ADR-41) |
| Acceptance | Integration acceptance test | one use case, which is one transaction (ADR-43) | the use case through its public boundary, with the Spring context and the real PostgreSQL | use-case `scenarios.feature`, `<UseCase>UseCaseAcceptanceTest` in `GatewayCucumberIT` (`reconcile-acceptance-tests`) |
| Acceptance | Component acceptance test | a complete workflow of several use cases within one bounded context: a domain process | real business logic of the context; its neighbours (other contexts, PostgreSQL, Keycloak, PostgreSQL) simulated by stand-ins | the domain process's `S<NN>-<slug>.feature` beside its `S<NN>-<slug>.md` in `doc/design/domain/<context>/processes/`, glue `<Process>ComponentAcceptanceTest` in `bdd/<context>/processes/<process>/`; a global process across contexts is `EndToEndScenariosIT` instead |
| Technical | Unit test | one tricky technical detail: parsing, rounding, encoding, a retry rule, an error branch | the class alone, a stand-in in the JVM where needed | `<Class>Test` |
| Technical | Integration test | one adapter in its real environment | the real system: the shared PostgreSQL, Keycloak, PostgreSQL | `<Adapter>IT` (`write-integration-and-end-to-end-tests`) |
| Technical | Contract test | an agreement between two sides, verified by each side independently | the consumer against a stand-in that plays the agreement; the same agreement against the real provider | see "Contract tests" below |

* **One use case per integration acceptance test, so a failure names what broke.** Its `When` calls one use case once;
  a workflow of several use cases is a component test, never one long scenario.
* **One transaction, checked as a postcondition:** a scenario of a transactional use case checks that all its changes
  are committed together (both balances of a transfer), and its refusal or failure scenario checks that none is stored.
* **Component acceptance tests prove the domain processes (maintainer, 2026-12-06):** every domain process that runs
  several use cases has a scenario per path through it, in its own feature beside the process, each
  `@id:scn~<context>.<process>-<behavior>~1` with `# Covers: bp~<process>~1` and `# Needs: at`; the process item then
  declares `Needs: uc, scn`. The glue calls the process's use cases in order through their public boundaries, as the
  process orders them, on one coherent starting state (precondition), and checks the end state (postcondition), with
  `[at -> scn~...]` above the `@When` that starts the workflow. Stand-ins in the test's JVM replace the neighbours (other
  contexts, PostgreSQL, Keycloak); the real systems are the integration tests' job. A domain process with one use case is
  proven by that use case's integration acceptance test, and a global process by its end-to-end scenario.
* **Contract tests:** every stand-in that plays an external system (`FakeDatabase` for the PostgreSQL wire protocol, the
  Keycloak stand-in for the token endpoint, the PostgreSQL stand-in) is the consumer's side of an agreement. The same
  interactions, requests and the answers the stand-in gives, run against the real system in an integration test, so a
  stand-in never answers what the real system does not; a behavior learned in a probe is added to both sides. For the
  gateway as provider, the published client (`ddc-client`), the OpenAPI document, and the drivers' conformance
  corpus are the agreements: the controller tests and the corpus run on the server's side, the client's tests on the
  client's.
* **No business rule in a technical test, no technical detail in a scenario:** a technical test never becomes the only
  proof of a rule, and a Gherkin scenario never checks a technical detail (see "Choosing unit or integration tests").

* **Aim above 95%, so the 90% gate passes the first time:** plan the unit and unit-level acceptance tests of the new
  and changed classes for about 95% coverage, not for the gate's 90%: a plan aimed at 90% lands just below it, and every miss costs another round of tests plus a second coverage check and Sonar run.
  Cover the error branches, the unused interface methods, and the configuration paths a real connection never reaches
  (as `WireProtocolClients.pin`) in the first round, with stand-ins where needed.
* **Acceptance tests come first:** the domain model's business logic and every use case are covered by Cucumber
  acceptance tests traced to their OpenFastTrace requirements and `dom~` items, never only by unit or integration
  tests.
* **The level of an acceptance test is a decision per rule:** a domain rule runs on domain objects (a unit acceptance
  test); a use case runs as an integration acceptance test; a workflow of several use cases in one context runs as a
  component test. Choose the cheapest level that proves the rule, and move a rule down to the domain model when a use
  case only passes it through.
* **Preconditions and postconditions:** every Gherkin scenario of domain business logic asserts its preconditions (a
  `Given` that states and checks the starting state, such as "the account holds 100") and its postconditions (`Then`
  steps that check every outcome, also what must stay unchanged or must not appear).

## Choosing unit or integration tests

**Test levels (ADR-97, `doc/design/testing_strategy.md`).** Pick the level from the trace item: a `dom` rule runs
`@domain` with `AggregateScenario` (ADR-96); a use case `@integration` on the shared PostgreSQL; behavior across the
gateway `@component`; a process end to end. Give a scenario every level tag that adds proof, and let each level's
runner bind its own glue. Grow each issue's Rewind Bank slice first (its `## Demo Slice`).

Decide by where the risk lives:

* **Unit tests only** (`Needs: impl, utest`): the logic is pure and depends
  on nothing external, for example parsing, formatting, validation, state
  transitions, or the architecture rules (`ModularityTest`,
  `*ArchitectureTest`).
* **Integration tests only** (`Needs: impl, itest`): the code is mostly
  wiring with little logic of its own, so a stand-in would just repeat the
  implementation. Examples are Flyway migrations, Spring auto-configuration,
  and application startup with the health check. The value is in "does it
  work against the real database or framework?"
* **Both** (`Needs: impl, utest, itest`): the code has its own logic and
  talks to an external system, for example the completed event publication
  purge and the PostgreSQL event publication repository. Unit tests cover the
  edge cases quickly; the integration test proves that the real database
  behaves as assumed (it found that PostgreSQL rejects prepared `DELETE`s other
  than `<column> = ?`).

Functional Gherkin scenarios (`scn` items in `doc/design/domain/*/specs`) always need `at` (ADR-8): they
describe behavior seen from outside the system and are tested through the
repository's acceptance-test convention. Every use case is delivered with its
`<UseCaseName>UseCase`, `<UseCaseName>UseCaseAcceptanceTest`,
`<UseCaseName>UseCaseFixture` (delegating to capability, domain, or global
fixtures), and `<UseCaseName>ControllerTest` for its REST endpoints (ADR-14,
ADR-7, ADR-15), and never as CRUD on tables.

Do not create Gherkin scenarios for a test whose primary claim is
technical/non-functional: ArchUnit, module boundaries, static analysis,
dependency or vulnerability scans, performance/resilience, migration, startup,
or adapter compatibility. Attach that test's narrow `utest`/`itest` evidence
to the relevant quality requirement, constraint, or ADR. For a mixed test,
separate actor-observable assertions from technical assertions where possible.

### Integration tests with several instances (ADR-52)

Every change that writes shared state (a database, the journal, a secret store, a cache another instance relies on)
gets an integration test that models several instances: two or more runners, stores, or use cases acting at the same
moment in parallel threads, or two application contexts, against the real system, asserting the end state. Probe the
real system's behavior first when it is unknown; a race found this way is fixed in the design (a leader-only job, a
record every instance follows, a conditional write), not by a retry that hides it.

### Integration tests: realistic, but fast

* **Realistic:** run the parts the test is about for real, above all PostgreSQL
  (Testcontainers, the supported version) and Spring's wiring. Replace only
  what is outside the test's purpose: remote services, the clock, randomness.
  An integration test full of mocks proves nothing a unit test does not.
* **One test per path, edge cases in unit tests:** cover each way through
  the real system once (success, the important failure), and test the
  combinations and error branches with unit tests. Integration coverage is
  reported, not gated; unit coverage must stay at least 90%.
* **Fast:**
  * share expensive environments: one PostgreSQL container per test run
    (`SharedTestDatabase`), Testcontainers reuse locally
    (`testcontainers.reuse.enable=true`), and Spring's test context cache
    (the same configuration in every `@SpringBootTest`, no
    `@DirtiesContext`, no per-class `@MockitoBean` that forks the context);
  * isolate tests by data, not by restarting: unique IDs, listener names,
    schemas, users, roles, and grants per test, and cleanup of only what the
    test created, because the integration tests run in two JVMs at once
    against one PostgreSQL (ADR-35);
  * never `Thread.sleep`; wait for a condition with Awaitility and a short
    poll interval;
  * keep test data small, and test volumes or throughput in a separate,
    tagged suite;
  * split slow suites across parallel GitHub Actions jobs (a matrix by
    profile or module), and cache Maven dependencies and Docker images;
  * use a faster database such as H2 only where the database is not what the
    test checks (for example a Spring wiring test). Never for SQL whose
    PostgreSQL behavior matters: PostgreSQL's dialect and limitations (for example
    prepared `DELETE` only with `<column> = ?`) are exactly what integration
    tests must find;
  * watch the durations in the failsafe reports and fix the slowest test
    first;
  * tag an integration test `@Tag("Slow")` when its own run takes more than about 5 seconds, or it starts a container of its
    own. It then runs only in the daily CI build, or with `scripts/local-ci.sh --slow` when the user asks (ADR-34). Add it to the
    table of slow tests in `doc/developer_guide.md`, and when a change may affect a test in that table, warn the user, name it,
    and suggest running it in addition.

OpenFastTrace fails both ways: on a missing test kind the item needs, and on
a `[utest -> ...]` or `[itest -> ...]` tag the item does not declare. When a
test of another kind traces an item correctly, add the kind to `Needs:`
rather than removing the tag.

> **Requirements, threats, and decisions (`AGENTS.md`):** every trace item traces upward and carries its evidence
> (ADR-166, `TraceRulesArchitectureTest`): a decision covers what it serves, a threat what it endangers (ADR-163), a
> constraint nothing; a covered item lists the covering type in its `Needs`; a draft ADR needs `utest` or `itest`, and
> `impl` only where production code carries it. Requirements file by ADR-9; behavior a client sees is a requirement
> with scenarios, and code and test tags never point at a `req~`.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.

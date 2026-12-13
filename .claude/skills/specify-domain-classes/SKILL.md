---
name: specify-domain-classes
description: Specify the business rules of a domain class (value object, entity, aggregate, domain service, or domain event) as a dom item with one Gherkin scenario per rule and a domain acceptance test on the class itself, and remove the unit tests that check the same rules (ADR-41). Use when an issue adds or changes a domain class that holds a business rule, when the user asks to describe, specify, or test the domain model or its business rules, and when reviewing a branch for rules without a scenario.
---

# Specify domain classes

A domain class that holds a business rule is specified by a **dom item** (`dom~<domain-class>~1`) with **one scenario
per rule**, proven by a **domain acceptance test** on the class itself (ADR-41). The chain stands on its own:

```text
dom~<domain-class>~1                        the class and what it is responsible for
  ← scn~domain-<domain-class>_<rule>~1      one scenario per business rule
      ← [at -> scn~...]                     the step of the domain acceptance test that runs it
```

Dom items cover no requirement or use case, and scenarios cover only their dom item. Requirements keep
`feat → req → scn`; a rule a client sees through a use case keeps one use-case scenario per outcome too.

Three ideas behind it (ADR-41):

* **Business rules of domain classes belong to the domain language.** The class's name, states, and rules are glossary
  terms, so its rules are business rules: exposed as Gherkin scenarios a domain expert can read, and covered by
  acceptance tests, never treated as technical details that only a unit test sees.
* **The domain model reflects all requirements at once.** It belongs to no single requirement; it fits every requirement
  into one network of concepts and rules. That is why a dom item covers nothing.
* **It is the best model so far, and it keeps changing.** Review it regularly and refactor it toward deeper insight
  whenever a concept is clumsy, a rule lives in two places, or a new requirement does not fit naturally, so that it gets
  more effective, more insightful, and less confusing. The scenarios keep each rewrite safe: change the model, keep them
  green, and rename them only when the language itself changes.

## Gate first

Before any edit, answer in the conversation, and wait for the maintainer when an answer is unclear (ADR-39):

1. Which domain classes does the change add or touch? Classify each by its tactical role, not its name: value object
   (no identity, immutable), entity (identity across state changes), aggregate (guards a group's consistency), domain
   service (stateless operation of no single object), domain event (a past-tense fact raised inside the domain). An
   input from outside called `...Event` is usually a value object.
2. Which business rules does each hold? A rule passes all three questions: it computes, decides, derives, or rejects
   something; a domain expert could state it in the glossary's words; a user or client would see its bug. Only the first
   → a technical detail, a unit test at most. None → the class only carries data: no item, no unit tests for getters.
3. Which tests prove those rules today (unit tests, use-case tests), and which unit tests are technical and stay?

Test a rule where it lives: when one class carries a value and another decides with it, the scenario belongs to the
one that decides. An inner value object of an aggregate is proven through its root.

### Entity, value object, or domain service

* Behavior of one entity, or of entities inside one aggregate, goes into that aggregate.
* A value with behavior and no identity (an amount, a rate) is a value object, immutable, equal by its values.
* A rule that needs two or more aggregates of the same context, and belongs to none of them, is a **domain service**.
  For example, whether a transfer is allowed depends on both accounts. A domain service is stateless, is named in the
  glossary's words, takes and returns domain objects, and has no infrastructure. It is called by a use case, a policy,
  or an aggregate, never from outside the context, and it gets its own dom item like any class with a rule.
* Login, logging, or transport is never a domain service; it is an application or infrastructure concern.

## Layout

| Item | Location | Name |
|---|---|---|
| dom item | `doc/design/domain/<context>/domain/<domain_class>.md`, listed in that folder's `index.md` | `dom~<domain-class>~1` |
| scenarios | `doc/design/domain/<context>/domain/<domain_class>.feature`, beside the item, tagged `@domain-class` | `scn~domain-<domain-class>_<rule>~1` |
| acceptance test | `<DomainClass>DomainAcceptanceTest` in the domain class's own test package | `[at -> scn~...]` above the step that runs each scenario |

`<domain-class>` is the class name in kebab case, `<domain_class>` in snake case: `TurnDecision` → `turn-decision`,
`turn_decision`. Show the planned files and IDs once, and move nothing before the maintainer confirms it.

## The dom item

```markdown
# Log Transaction

`dom~log-transaction~1`

The Log Transaction is one whole entry of the log: ... (its responsibility in one to three sentences, from which inputs,
what it holds; it does not restate the scenarios)

Needs: scn
```

`Needs: scn` and nothing else, and no `Covers:` line. The heading is the class name in the glossary's spelling. The
context's `model.md` cites the item next to the rule it states.

## The feature

* Named after the class, with a one-sentence description, tagged `@domain-class` (and `@pending` while the class does not
  exist yet).
* One scenario per business rule, named after the rule; a Scenario Outline for several examples of the same rule.
* Each scenario has exactly `# Covers: dom~<domain-class>~1` and `# Needs: at` (no `Needs` while pending).
* The domain's words only: glossary terms, no actor, endpoint, request, transport, file, tool, or framework.
* Each scenario is the complete rule: the condition, the action, and every observable outcome, also what must not appear.
* **Preconditions and postconditions (maintainer, 2026-12-05):** a `Given` states the starting state and its acceptance step checks
  that the domain object really is in it before the action; the `Then` steps check every postcondition, the changed
  values, the published events, and what must stay unchanged.

## The acceptance test

**Test levels (ADR-97, `doc/design/testing_strategy.md`).** Pick the level from the trace item: a `dom` rule runs
`@domain` with `AggregateScenario` (ADR-96); a use case `@integration` on the shared PostgreSQL; behavior across the
gateway `@component`; a process end to end. Give a scenario every level tag that adds proof, and let each level's
runner bind its own glue. Grow each issue's Rewind Bank slice first (its `## Demo Slice`).

1. Cucumber glue on the domain class directly, a unit acceptance test (`implement-issue`, "Every test has a job"): no
   application service, no adapter, no port double, no Spring, no database, HTTP, or network; inputs
   built with the domain's own constructors and factories. It sits in the class's own test package, so it reaches
   package-private code without widening the public API.
2. The `[at -> scn~...]` marker goes above the step method that runs the scenario (usually the `@When`).
3. Step texts are unique across all domain glue, because one runner (`DomainClassCucumberTest`) loads all of it.
4. Write it red first, or check afterwards: break each rule in a copy of the implementation, see its scenario fail,
   restore the file.

## Unit tests

* A business rule is proven once, by its domain scenario: remove the unit tests that check the same rule.
* Keep unit tests for technical details: wire formats, zero values, degenerate input, limits, encodings, adapters
  against real tools, and application-service wiring (one example per outcome).
* Decision markers stay satisfied: if a removed test carried the only `[utest -> dsn~...]` of a decision, move the
  marker to a technical test that asserts that decision's rule (ADR-38), and confirm with the trace.

## Verify

* `DomainClassCucumberTest`, `DomainClassSpecificationArchitectureTest`, `SpecificationLayoutTest`, and the unit tests.
* The trace: `./mvnw -q -o verify -DskipUnitTests=true -DskipITs -DossindexSkip=true`.
* Report the files, the IDs, the trace result, and which unit tests were removed or kept and why.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.

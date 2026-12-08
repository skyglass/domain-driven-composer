---
name: reconcile-domain-model
description: Reconcile the Gherkin scenarios of a bounded context with its domain documents (glossary.md, model.md, entity_model_relationship.md, use_cases.md, processes) - scenario first, before acceptance tests and code. Use in step 2 of the reconciliation sequence of implement-issue, when the user says "reconcile domain model", and whenever scenarios were added or changed.
---

# Reconcile the domain model with the scenarios

Step 2 of the reconciliation sequence (`implement-issue`, "Reconciliation sequence"): the scenarios were reconciled with the
backlog issue in step 1; now the domain documents must explain every scenario. The domain documents are the source of
domain meaning; the scenarios are its observable examples. Fixture details, HTTP mechanics, and test helpers never become
domain concepts. The code side (Code Mapping, Java types) is `sync-domain-model`, step 4.

> **Domain classes (ADR-41):** a domain class that holds a business rule (a decision, a derived value, a validity, a
> state transition) is specified by a dom item, `dom~<domain-class>~1` in
> `doc/design/domain/<context>/domain/<domain_class>.md`, with one scenario per rule in `<domain_class>.feature` beside
> it, proven by `<DomainClass>DomainAcceptanceTest` in the class's own test package, on domain objects, without Spring;
> follow `specify-domain-classes`. A rule a client sees through a use case keeps its use-case scenario too, and unit tests
> stay for technical details.

## Route each scenario file to its context

```text
doc/design/domain/<context>/requirements/<requirement>/<use-case>/scenarios.feature
doc/design/domain/<context>/{glossary.md, model.md, entity_model_relationship.md, use_cases.md, feature.md, processes/}
```

The context is the first folder after `doc/design/domain/` (ADR-9, `SpecificationLayoutTest`). Group the selected
scenario files by context and reconcile one context at a time, with all its scenario files read before any edit. A term
used by two or more contexts goes to `doc/design/domain/glossary.md`; every other term stays in the context's glossary.

## Read before changing

`doc/design/domain/README.md` ("Where something new goes"), the global glossary and `context_map.md`, the context's four
documents, `feature.md`, its `processes/`, the requirement (`requirement.md`) of each scenario folder, and the governing
ADRs. Preserve every `req~`, `uc~`, `bp~`, and `scn~` ID; before renaming or superseding one, apply
`.agents/skills/reconcile-oft-trace-items/SKILL.md`. Name every new term with the `naming` skill.

## Translate scenario evidence into the model

| Scenario evidence | Where it goes |
|---|---|
| The actor of the When | The use case's actor in `use_cases.md` (a term of `doc/design/domain/actors.md`) |
| Given state and business nouns | An aggregate, entity, value object, or state in `model.md` and `glossary.md`; never a fixture or parser detail |
| When action and its values | One use case (`use_cases.md` row and `uc~` item) and its input, serving exactly the scenario's requirement; a use case another requirement already uses gets a new use case for this one (`implement-issue`, "Requirements, use cases, and scenario groups") |
| Then outcome or state | The returned read model or state transition, and the invariant that decides it, in `model.md` |
| A refusal with a reason | The reason in the glossary, the invariant that refuses, and the error reason of the API (ADR-16) |
| Valid and invalid variants of one action | One use case and one invariant with both branches, never two use cases |

Then apply the checklist "Required scenario-and-rule synchronization" of `sync-domain-model` to the documents (glossary,
model, entity relationships, use cases, references, singletons, associations); it is the one list, so it is not repeated
here. Every use case also needs a process step (`processes/S<NN>-*.md`, called by a global process) and its row in
`doc/design/processes/README.md` (ADR-33, ADR-10, `maintain-end-to-end-scenarios`). The process names the use case in
its own `## Use Cases` table; `use_cases.md` lists neither processes nor scenario files, because the processes and the
folder layout already say which belong to a use case (`ActorProcessUseCaseArchitectureTest`, `SpecificationLayoutTest`).

## Event Storming from scenarios (ADR-122)

Before the model changes, derive the context's timeline in `event_storming.md` (beside `model.md`) from all its
scenario files. Write each piece in the glossary's words, events in the past tense and commands in the imperative
(`naming`).

| Scenario evidence | Timeline piece | Goes to |
|---|---|---|
| The actor of the When | Actor | `use_cases.md`, `doc/design/domain/actors.md` |
| The action of the When | Command | Commands table of `model.md` (actor, aggregate, events, failures, ADR-44) |
| What the Then states happened | Domain event (past tense) | Events table of `model.md`, with its channel |
| The Given | Earlier events (given events, when a command, then events, ADR-96) | the aggregate's test |
| "Whenever X, then Y", a step nobody commands | Policy | Processes table: a process manager, a consumer-group handler, or a deadline |
| A read in the Then | Read model | current, history, or typed views (ADR-108, ADR-109) |
| A system outside the context | External system | a translator in `adapter/in/<source>` (ADR-124) |
| The nouns the events change | Aggregate (with entities and value objects) | Aggregates table of `model.md` |
| An open question | Hotspot | `doc/design/open_issues.md` |

Then find the boundaries:

* **Pivotal events** (an event after which the work or its owner changes, like `TransferRequested`) and **changes of
  persona** mark context boundaries. A context is no smaller than one aggregate with its services and no larger than
  one cohesive bounded context (`constr~contexts-work-as-microservices~1`). When unsure, keep it coarser: splitting a
  context later is easier than merging two.
* **One event changes one aggregate.** An event that changes two is two events, or a missing aggregate.
* **A rule that needs two aggregates** is a domain service of the context (`specify-domain-classes`), or a process
  manager when it spans transactions.
* **Between contexts, react to events** (the publisher's Event API is the published language, ADR-123); inside a
  context, a use case orchestrates (ADR-47).

Rewind Bank's `doc/demo/rewind-bank/event_storming.md` is the worked example.

## Sequence and handoff

1. Map each scenario: file, `scn~` ID, requirement, context, use case; update the context's `event_storming.md` timeline.
2. List the gaps (terms, aggregates, values, invariants, use case, failures, process step) before editing.
3. Update glossary and `model.md` first, then `entity_model_relationship.md`, `use_cases.md`, and the process.
4. When an actor, boundary, entity, relationship, cardinality, or process step changed, run `reconcile-diagrams`.
5. Check that every scenario's actor, input, outcome, and refusal is in the documents; never copy a scenario into prose.
6. Report the mapping, the changed files, and every gap left open (a backlog issue or `open_issues.md` entry, confirmed by
   the user).

`SpecificationLayoutTest`, `ActorProcessUseCaseArchitectureTest`, and the OpenFastTrace trace check the structure; this
review checks the meaning.

> **Requirements, threats, and decisions (`AGENTS.md`):** no decision and no threat is created out of nowhere. A
> requirement (`req~`) lives in its bounded context, a product-wide one in `doc/design/domain/requirements/global/`, a
> security one that no context owns in `doc/design/domain/requirements/security/`; it covers its feature and needs
> `scn`, plus `dsn` and/or `thrt` when one covers it. A constraint (`constr~`) is a root item that covers nothing and
> needs `dsn`. A threat (`thrt~`, in the security assessment, ADR-163) covers what it endangers (a security
> requirement, a constraint, or an ADR) and needs `dsn`. A decision (`dsn~`, an ADR) covers at least one requirement,
> constraint, threat, or broader ADR, from the start, even while proposed; promoted to `draft`, it needs `utest` or
> `itest`, and `impl` only where production code carries it, never as a placeholder. Every covered item lists the covering type in its `Needs`, also a proposed ADR;
> ADR chains have no cycle (ADR-166). Behavior a client sees is always a requirement with scenarios; code and test tags never point at a `req~`.

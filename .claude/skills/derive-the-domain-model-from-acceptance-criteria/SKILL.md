---
name: derive-the-domain-model-from-acceptance-criteria
description: Derive the aggregates, identity, fields and their domain types, commands, events with versions, channels, and business processes a backlog issue needs from its acceptance criteria, tasks, and scenarios and the context's current domain model, and write them into model.md, glossary.md, and the entity diagram. Step 1 of regenerate-the-domain-model; also run alone when planning an issue or reviewing whether a model covers its criteria.
---

# Derive the domain model from acceptance criteria

The first step of `regenerate-the-domain-model`. It changes only the domain documents of the context
(`doc/design/domain/<context>/`); the Java model follows from them in the next step.

## Read

* The issue's Goal, Acceptance Criteria, Tasks, and Demo Slice; the scenarios of its requirements.
* The context's `model.md` (aggregates, commands, events, processes, Code Mapping), `glossary.md`,
  `entity_model_relationship.md`, and `use_cases.md`; for a demo, `doc/demo/<demo>/model.md`.
* The deployed domain schema, when the context is deployed (`compile-the-domain-schema`).

## Derive, by the event-storming timeline (ADR-122)

For each criterion and scenario, in time order:

1. **Events:** each fact the criterion makes true is a past-tense event (`MoneyDeposited`), with the fields a later reader
   needs, version 1 when new, and the channels its consumers read (`ledger`).
2. **Commands:** each intention that causes an event is a command (`Deposit`) with its actor, the aggregate it targets
   (`@TargetAggregateId`), and its failures as error codes.
3. **Aggregates:** the commands that must be decided together, in one transaction, form an aggregate; its identity is
   one field (`accountId`), and its fields are the state its rules need, each with a domain type: `TEXT`, `INTEGER`,
   `DECIMAL(p,s)`, `BOOLEAN`, `TIMESTAMP`, `UUID`, or `JSON`.
4. **Processes:** a reaction that spans aggregates, waits, retries, or decides over time is a process manager (ADR-170)
   with its start and end events, steps, branches, and routes, never a second write in one transaction.
5. **Rules:** each decision is a rule of the aggregate or a domain service, specified by a `dom~` item
   (`specify-domain-classes`, ADR-41).

Name every element with the `naming` skill (ADR-23), and reuse an element the model already has before adding one.

## Changing a deployed element

A change to an element that is deployed is written as the change, not as a new model: an added optional field with its
default, a new event version with its upcast (ADR-73), a new step of a process version. Mark it in `model.md` so that
`upgrade-a-deployed-domain-model` can plan its expand and contract.

## Report

The added and changed elements per criterion, the criteria no element serves, and the open questions. Stop for the
maintainer's answer before the next step.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.

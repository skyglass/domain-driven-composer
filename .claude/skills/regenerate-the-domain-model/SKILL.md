---
name: regenerate-the-domain-model
description: Rebuild a bounded context's whole persistence from its domain model and a backlog issue's acceptance criteria, by combining the composable skills in order - derive the domain model, annotate it in Java, compile the JSON domain schema, generate the event and state tables, and, for a model already deployed, upgrade it by expand and contract with rewind and replay. Use when an issue adds or changes an aggregate, field, command, event, version, channel, or business process, from implement-issue (steps 2 to 4), create-backlog-issue, and reconcile-domain-model, and when the user asks to regenerate or rebuild the domain model.
---

# Regenerate the domain model

A change to what a context stores is never written by hand at one level: it starts from the acceptance criteria and the
current domain model and is regenerated down to the database, the event history (an append-only, time-series event
table, the only source of truth) and the current state (relational state tables derived from it). Every level is
generated from the one above, so they cannot disagree (ADR-72, ADR-82, `constr~event-sourcing-integrity~1`).

## The chain

Run these skills in order. Each is complete on its own and can be run alone; this skill only combines them and stops at
the first step that reports an open question.

| Step | Skill | From | To |
|---|---|---|---|
| 1 | `derive-the-domain-model-from-acceptance-criteria` | the issue's acceptance criteria and tasks, the context's scenarios, and its current domain model | `model.md`, `glossary.md`, `entity_model_relationship.md`: aggregates, identity, typed fields, commands, events with versions, channels, processes |
| 2 | `annotate-the-domain-model` | the domain model | the annotated Java model: `@Aggregate`, `@AggregateId`, `@Field`, `@DomainEvent(version, channels)`, `@CommandHandler`, `@EventSourcingHandler`, and the generated bases with a generation gap |
| 3 | `compile-the-domain-schema` | the annotated model | `META-INF/sgc/domain-schema.json`, compared with the deployed one |
| 4 | `generate-the-event-and-state-tables` | the domain schema | the event table, the state tables, the outbox, and their migration, in the plugin's dialect |
| 5 | `upgrade-a-deployed-domain-model` | the comparison of step 3, for a model already deployed | a changed process: every running instance drained out of the old version and replayed in the new one, in one release; a changed contract between parts: expand and contract with upcasts |

Step 5 runs whenever step 3 finds a difference to a deployed schema; a model that was never deployed skips it.

## Where it is called

* `implement-issue`: step 1 is part of the reconciliation sequence's step 2 (with `reconcile-domain-model`), steps 2 to 5
  of its step 4 (with `sync-domain-model`).
* `create-backlog-issue`: step 1 only, as a list in the issue's Design of the model elements the issue adds or changes,
  without writing them.
* `reconcile-domain-model`: when a reconciled scenario adds or changes a stored element, it hands over to this skill.
* The demos' clients (`bank-app`, `market-app`, `shop-feed`) are built and upgraded only through this chain.

## Rules

* **Generated, never edited:** steps 2 to 4 write generated code and SQL; a developer writes only the business logic in
  the subclass of a generated base (ADR-82). A hand edit of a generated file is a defect: change the model instead.
* **Each level traces upward:** a model element names the criterion or scenario it serves; a generated type names its
  model element in the Code Mapping (`sync-domain-model`).
* **A deployed model is upgraded, never replaced:** a model that clients or stored events already use changes only
  through step 5; nothing is lost, nothing is applied twice, and every state can still be rebuilt by replay.
* **Report** after each step what it generated and its open questions, before the next one starts.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.

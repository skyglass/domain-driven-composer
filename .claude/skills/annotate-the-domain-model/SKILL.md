---
name: annotate-the-domain-model
description: Turn a context's domain model into the annotated Java model - @Aggregate, @AggregateId, @Field with its domain type, @DomainEvent with version and channels, @CommandHandler, @EventSourcingHandler, @TargetAggregateId - generated as records and abstract bases with a generation gap, so the developer writes only the business logic. Step 2 of regenerate-the-domain-model; also run alone when a client application's model is written or changed.
---

# Annotate the domain model

The second step of `regenerate-the-domain-model`. Input: the context's `model.md` and `glossary.md` (step 1). Output:
the Java model that the composer compiles (ADR-72).

## Generate, never hand-write the shape (ADR-82)

| Model element | Java |
|---|---|
| Aggregate | an abstract `<Aggregate>Base` annotated `@Aggregate("<name>")`, generated; the developer's `<Aggregate> extends <Aggregate>Base` holds the rules |
| Identity | one field `@AggregateId` |
| Field | `@Field`, with `type = "DECIMAL(12,2)"` when the Java type alone does not name it (a `BigDecimal` always does) |
| Command | a record with `@TargetAggregateId` on the identity of its aggregate, handled by a `@CommandHandler` method |
| Event | a record `@DomainEvent(aggregate = "<name>", version = n, channels = {...})`, applied by an `@EventSourcingHandler` method, which is the only place state changes (ADR-81) |
| Process | the generated base of the process manager (ADR-170) |

Until the generator exists (`generate-the-aggregate-model-from-the-domain-specification`), write the same shape by hand
and mark it to be replaced; the Rewind Bank `Account` of `ddc-demo` is the reference.

## Rules

* A generated file is never edited; change the model and generate again.
* Place every class with `design-domain-architecture`: the annotated model is the domain layer of its context.
* Keep the Code Mapping of `model.md` in step (`sync-domain-model`): a generated type switches its row to `IMPLEMENTED`.
* A deployed event keeps its version and record; a changed event is a new version beside it, with an upcast (ADR-73).

## Check

The module builds with `ddc-composer` as an annotation processor; every refusal (`E-COMP-*`) is fixed in the model, not
by weakening the annotation. Then run `compile-the-domain-schema`.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.

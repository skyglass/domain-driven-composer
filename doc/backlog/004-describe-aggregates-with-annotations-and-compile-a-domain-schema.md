# Describe Aggregates with Annotations and Compile a Domain Schema

**Milestone:** OS-1

## Goal

Let a developer describe aggregates, identity, fields and their types, commands, events with versions, and channels with Java annotations, and get the JSON domain schema from the build.

## Design (proposed, to be confirmed with the maintainer)

* `ddc-model` holds the annotations of the command and event model (ADR-81): `@Aggregate`, `@AggregateId`, `@Field(type)`, `@CommandHandler`, `@EventSourcingHandler`, `@TargetAggregateId`, `@DomainEvent(name, version, channels)`, `@Upcaster`, `@EventHandler`, `@ResetHandler`, `@SqlQuery`, `AggregateLifecycle.apply`, and the domain types (`TEXT`, `INTEGER`, `DECIMAL(p,s)`, `BOOLEAN`, `TIMESTAMP`, `UUID`, `JSON`).
* `ddc-composer` is an annotation processor (`DomainSchemaProcessor`) that builds a `DomainSchema` from the annotated elements and writes `META-INF/ddc/domain-schema.json` with Jackson.
* Errors are processor errors on the element, with error codes (ADR-48).
* `ComposerCucumberIT` compiles fixture sources with the processor (`javax.tools`) and checks the schema and the messages.

## Dependencies

* `read-every-secret-through-secret-references-from-vault` (error codes, ADR-48)

## Demo Slice (Rewind Bank)

Hand-annotated `Account` compiles into the domain schema of Rewind Bank.

## Acceptance Criteria

* The scenarios of `domain-schema-compiler` pass.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [ ] Write the annotations and the domain types.
- [ ] Write the processor and `DomainSchema`.
- [ ] Write the acceptance tests and remove `@pending`.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~describe-aggregates-with-annotations~1
* dsn~build-time-repository-generation~1
* dsn~command-and-event-sourcing-handlers~1

## Planning Audit

Overall: PENDING

Sources read: none yet; the first workflow step of this issue completes the audit.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PENDING | | |
| trace-targets-exist | REQUIRED | PENDING | | |
| dependencies-done | REQUIRED | PENDING | | |
| open-questions-resolved | REQUIRED | PENDING | | |
| scope-stays-in-bounds | FLAG | PENDING | | |
| failure-paths-tested | FLAG | PENDING | | |
| scales-without-architecture-change | FLAG | PENDING | | |
| events-stay-the-source-of-truth | FLAG | PENDING | | |
| built-as-the-gateways-own-client | FLAG | PENDING | | |

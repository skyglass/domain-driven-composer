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
- [ ] Write the composer's Cucumber suite (`ComposerCucumberIT`) and include the context `composition` in
      `CucumberSuitesArchitectureTest` (ADR-7; maintainer, 2026-12-08).
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~describe-aggregates-with-annotations~1
* dsn~build-time-repository-generation~1
* dsn~command-and-event-sourcing-handlers~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, `doc/design/domain/composition/feature.md`, `use_cases.md`, and the
scenarios of `domain-schema-compiler`, `doc/design/architecture_decisions.md` (ADR-7, ADR-42, ADR-48, ADR-72, ADR-77,
ADR-81, ADR-119), `error_code_config.yml`, `CucumberSuitesArchitectureTest`, `doc/backlog/011.1-declare-each-schemas-configuration-and-route-statements-by-it.md`.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | `domain-schema-compiler`'s three scenarios cover `req~describe-aggregates-with-annotations~1` | |
| trace-targets-exist | REQUIRED | PASS | all three exist | |
| dependencies-done | REQUIRED | PASS | GH-8 `read-every-secret-through-secret-references-from-vault` is completed | |
| open-questions-resolved | REQUIRED | PASS | none open in `doc/design/open_issues.md` | |
| scope-stays-in-bounds | FLAG | PASS | the composer's Cucumber suite and its place in ADR-7's test are a task (maintainer, 2026-12-08) | |
| failure-paths-tested | FLAG | PASS | an aggregate without identity and an unsupported field type are refused with error codes (`COMP`) | |
| scales-without-architecture-change | FLAG | PASS | build time only | |
| events-stay-the-source-of-truth | FLAG | PASS | events with versions are part of the schema | |
| built-as-the-gateways-own-client | FLAG | PASS | the gateway's own aggregates, the first in 011.1, use these annotations (ADR-77) | |

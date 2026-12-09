# GH-19 Describe Aggregates with Annotations and Compile a Domain Schema

**Milestone:** OS-1

## Goal

Let a developer describe aggregates, identity, fields and their types, commands, events with versions, and channels with Java annotations, and get the JSON domain schema from the build.

## Design (confirmed by the maintainer, 2026-12-08)

* `ddc-model` holds the annotations that the domain schema needs (ADR-72, ADR-81): `@Aggregate(name)`, `@AggregateId`,
  `@Field(type)`, `@CommandHandler`, `@EventSourcingHandler`, `@TargetAggregateId`, and
  `@DomainEvent(name, version, aggregate, channels)`. `@Aggregate` and `@DomainEvent` are meta-annotated with their
  jMolecules terms (ADR-42).
* A field's domain type is text, as in the model tables: `TEXT`, `INTEGER`, `DECIMAL(p,s)`, `BOOLEAN`, `TIMESTAMP`,
  `UUID`, `JSON`. Without `type`, it is inferred from the Java type (`String` `TEXT`, `int`/`long` `INTEGER`,
  `boolean` `BOOLEAN`, `Instant` `TIMESTAMP`, `UUID` `UUID`); a `BigDecimal` names its precision and scale; any other
  Java type is refused. The dialect's own mapping comes with `generate-the-event-state-and-outbox-tables-in-the-dialect-of-a-plugin`.
* An annotation comes with the issue that gives it behavior, so none silently does nothing: `apply` with the aggregate
  root of `save-and-load-an-aggregate-with-a-generated-repository`, `@SqlQuery` with
  `query-with-raw-sql-in-a-domain-repository`, `@EventHandler` and `@ResetHandler` with
  `replay-events-into-event-handlers`, `@Upcast` with `evolve-the-domain-model-without-breaking-older-clients`.
* `ddc-composer` is an annotation processor (`DomainSchemaProcessor`, a primary adapter) that reads the annotated
  elements into a `DomainSchema` through the use case `DomainSchemaCompilerUseCase` and writes
  `META-INF/ddc/domain-schema.json` with Jackson.
* Errors are processor errors on the element, with error codes (ADR-48, `E-COMP-<n>`).
* `ComposerCucumberIT` compiles fixture sources with the processor (`javax.tools`) and checks the schema and the messages.
* ADR-72 becomes `draft` with the domain schema as its first evidence; ADR-81 stays `proposed` until
  `save-and-load-an-aggregate-with-a-generated-repository` gives its rule a runtime (maintainer, 2026-12-08).

## Dependencies

* `read-every-secret-through-secret-references-from-vault` (error codes, ADR-48)

## Demo Slice (Rewind Bank)

Hand-annotated `Account` compiles into the domain schema of Rewind Bank.

## Acceptance Criteria

* The scenarios of `domain-schema-compiler` pass.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Write the annotations and the domain types.
- [x] Write the processor and `DomainSchema`.
- [x] Write the acceptance tests and remove `@pending`.
- [x] Write the composer's Cucumber suite (`ComposerCucumberIT`) and include the context `composition` in
      `CucumberSuitesArchitectureTest` (ADR-7; maintainer, 2026-12-08).
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~describe-aggregates-with-annotations~1
* dsn~build-time-repository-generation~1
* dsn~command-and-event-sourcing-handlers~1

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The scenarios of `domain-schema-compiler` pass | `ComposerCucumberIT`, 3 scenarios with `[at]` tags on `DomainSchemaCompilerUseCaseAcceptanceTest`, and the domain rules of `dom~domain-type~1` and `dom~aggregate-descriptor~1` in `ComposerDomainClassCucumberTest`, 20 scenarios, passed locally on 2026-12-08; unit coverage of `ddc-composer` 99.6%; `scripts/local-ci.sh --affected --sonar` passed every step, with 96.8% unit coverage of the 23 changed classes in the combined report of the new module `ddc-coverage` (maintainer, 2026-12-08), Sonar without issues or hotspots and its quality gate passed, and Grype clean | Verified |
| The demo slice's documents or generated artifacts exist and are traced | Rewind Bank's hand-annotated `Account`, `AccountOpened`, and `MoneyDeposited` (`ddc-demo`) compile into `META-INF/ddc/domain-schema.json`; `RewindBankDomainSchemaIT` (`[itest -> dsn~build-time-repository-generation~1]`, ADR-72 now `draft`) passed locally on 2026-12-08 | Verified |

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, `doc/design/domain/composition/feature.md`, `use_cases.md`, and the
scenarios of `domain-schema-compiler`, `doc/design/architecture_decisions.md` (ADR-7, ADR-42, ADR-48, ADR-72, ADR-77,
ADR-81, ADR-119), `error_code_config.yml`, `CucumberSuitesArchitectureTest`, `doc/changesets/0.1.1/025-declare-each-schemas-configuration-and-route-statements-by-it.md`.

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

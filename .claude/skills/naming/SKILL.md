---
name: naming
description: Choose or review a name with the naming conventions of ADR-23 - REST endpoints, fields, parameters, headers, enum values, error reasons, configuration properties, metrics, the domain model (glossary entries, aggregates, entities, states, commands, events, use cases, Mermaid model and entity diagrams), Gherkin features, scenario titles, and steps, OpenFastTrace item IDs and scenario IDs, ADR titles, backlog slugs, and Java packages, types, methods, and tests. Use whenever a new name is introduced or renamed, when writing or reviewing a backlog issue, specification, domain document, or code, and when the user asks about naming.
argument-hint: "<name or artifact to name> | review <path or PR>"
---

# Naming (ADR-23)

Names that clients, operators, documents, or other code depend on are hard
to change later, so every new name is checked before it is written. ADR-23
(`dsn~naming-conventions~1` in `doc/design/architecture_decisions.md`) holds
the rules; this skill applies them.

## Steps

1. **Find the concept in the glossaries first.** Search the owning bounded
   context's `glossary.md`, the global `doc/design/domain/glossary.md`
   (shared kernel), and the code:

   ```shell
   grep -rniE "<candidate>|<synonym>" doc/design/domain doc/design/architecture_decisions.md \
       doc/backlog ddc-gateway/src/main
   ```

   * The concept already has a term: use exactly that term (and its
     derived forms: `targetId` for the target ID, `TARGET_ID` in SQL).
     A static cross-resource reference is `<target>Id`; a dynamic reference
     also declares `<target>Type`. A copied target value omits `Id` and is
     qualified as a `Snapshot`, `Projection`, or `Copy` when it can be stale.
   * The candidate word already means **something else** (in this product,
     in a supported database, or in a neighboring technology): choose another word or a
     qualifier. Examples from this product: "storage purpose", not
     "operation type" (an operation is the administration operation);
     "journal partition columns", not the database's `PARTITION BY` keys.
   * The concept is new: add the term to the owning context's glossary in
     the same change, before scenarios, entities, fields, or classes use it.
2. **Apply the rules of the artifact** (table below).
3. **Check units, limits, and reserved words:** a plain number names its
   unit (`waitSeconds`, `sizeBytes`, `lagTransactions`); a point in time is
   `...Time` (RFC 3339); a limit says it is a maximum (`maxPageSize`); no
   name is a Java, Python, JavaScript, or SQL keyword (`from`, `to`,
   `order`, `class`).
4. **Smell test:** a preposition (`With`, `For`, `At`, `To`) or a question
   (`is...`, `has...` on a remote method) in a name usually hides a design
   problem (a missing view, a missing parameter, or a missing resource):
   redesign first, and keep the preposition only for an established
   relation (`afterTransactionId`, `Order-After`).
5. **Consistency sweep:** search for the old or alternative spellings of
   the same concept and rename them in the same change while they are only
   planned (backlog, proposed items); an implemented public name changes
   only through the API versioning policy.
6. **Choose one canonical type:** when a glossary concept needs a Java enum,
   value, state, or failure classification, identify its owning module and
   reuse that published type everywhere in the module. Do not create an
   equivalent internal enum or a same-meaning copy in another context. A
   separate type needs a qualified glossary term and a genuinely different
   lifecycle or meaning.
7. **Report** each name with the rule that decided it; for a review, list
   every violation with the artifact, the rule, and the proposed name.

## Rules per artifact

| Artifact | Rule | Examples |
|---|---|---|
| URL path | plural nouns in kebab case; ID segments named after the resource; a singleton child is singular and derived from one full-resource parent; table as `{schema}.{table}`; custom methods `:{imperativeVerb}` (`design-rest-endpoint`); `/admin` only for administration | `/api/v1/transactions/{transactionId}`, `/api/v1/drivers/{driverId}/location`, `/admin/subscriptions/{id}:pause`, `/log:findPosition` |
| JSON field, query parameter | camelCase, glossary term, unit suffix for plain numbers; static cross-resource reference ends in `Id`, dynamic reference pairs `Id` and `Type`, a copied foreign value is named as a snapshot/projection | `transactionId`, `authorId`, `targetId` + `targetType`, `authorSnapshot`, `waitSeconds`, `createTime` |
| HTTP header | Train-Case, standard header if one exists | `Idempotency-Key`, `Consistency-Token`, `Retry-After` |
| Enum value, state, error reason | upper snake case; states are adjectives or past participles; reasons name the cause | `ACKNOWLEDGED`, `HALTED`, `DELEGATION_NOT_AVAILABLE` |
| Configuration property | Spring kebab case under the module prefix; `Duration`/`DataSize` values carry the unit | `journal.apply.schema`, `journal.segment.max-size=128MB` |
| Metric | dot-separated lower case, unit as Micrometer base unit, not in the name when the meter has one | `database.tls.certificate.expiry` (days), `journal.corruptions` |
| Glossary term, aggregate, entity, value object | noun phrase; entity-model names in upper snake case | `Session overlay`, `LOG_TRANSACTION`, `APPLY_POSITION` |
| Association resource | domain noun for an adopted relationship, never a persistence-oriented join-table name; endpoint fields use `<target>Id`. A join table is only a naming candidate until the domain model accepts it. | `Membership` with `userId` and `groupId`, `CourseEnrollment` |
| Implicit-association command | imperative `Add<Managing><Associated>` / `Remove<Managing><Associated>`; request field is `<associated>Id` | `AddGroupUser` with `userId`, `RemoveGroupUser` |
| Polymorphic resource | one domain noun and immutable `kind`; kinds use glossary nouns, never Java subtype names | `Target` with `kind: reference` / `subscriber` |
| Command, domain event | command imperative, event past tense | `SubmitWriteStatement`, `LogTransactionsApplied` |
| Use case | the role that delivers its one requirement: `<object> <agent noun>` in kebab-case, derived from the requirement, never from an endpoint or a shared service = folder = `Feature:` name; class `<UseCase in CamelCase>UseCase`; scenario IDs `scn~<context>.<use-case>-<behavior>~1` (ADR-23, maintainer 2026-12-06; `implement-issue`, "Requirements, use cases, and scenario groups") | `protocol-login-admitter` for `log-in-through-postgresql-wire-protocol`, `client-session-opener` for `open-client-sessions-with-their-own-login`, `ProtocolLoginAdmitterUseCase` |
| Gherkin feature, scenario, step | `Feature:` = use case; scenario titles imperative behavior statements in glossary terms; actors by role and example name; steps third person present, same phrasing for the same fact everywhere | `Scenario: Reject a statement with a non-deterministic function`; `Given producer "orders-service" is authenticated with role SQL_GATEWAY_PRODUCER` |
| Glossary entry | one row per term, singular noun phrase in sentence case, defined once in the owning context, no synonyms as extra terms | `| Session overlay | The effect of one session statement ... |` |
| Model diagram (Mermaid) | nodes use model names (entities upper snake case, commands imperative, events past tense, policies noun phrases); relationship labels are verb phrases read left to right; ER attributes lower snake case with SQL type, same names as the attribute table | `APPLY_TARGET ||--o{ APPLY_RUN : "is applied by"`, `varchar target_id PK` |
| OpenFastTrace item | `<type>~<kebab-case-obligation>~<revision>`; name the obligation, not the issue; new revision only when the meaning changes | `req~apply-each-transaction-exactly-once~1`, `dsn~naming-conventions~1` |
| Scenario ID | `scn~<context>.<use-case>-<behavior>~<revision>` | `scn~event-store.append-events-appends-to-stream~1` |
| ADR title, backlog slug | ADR title states the decision; slug is an imperative verb phrase | "Applied position stored in the target"; `add-read-your-writes-wait-endpoint` |
| Java package | Spring Modulith module with the layers of ADR-20, the API model under ADR-22 | `io.github.skyglass.ddc.gateway.apply.domain`, `io.github.skyglass.ddc.gateway.apply.internal.adapter.postgresql` |
| Java type | noun with glossary terms; ports name the role; database implementations prefixed by their database (`Postgresql`); use cases `<UseCaseId>UseCase`; domain services `<Name>DomainService` and repositories `<Aggregate>Repository` in `<module>.domain` (ADR-19) | `SessionContext`, `LogApplier`, `JournalApplier`, `SubmitWriteStatementUseCase`, `ApplyTargetRepository` |
| Java method | imperative verb; `is`/`has` only for local, side-effect-free predicates | `apply`, `classify`, `isPartOfSettings` |
| Constant, error code | upper snake case; error codes from `error_code_config.yml` | `SETTINGS_ID_FORMAT`, `E-SG-API-121` |
| Test | `*Test` unit, `*IT` integration, `<UseCaseName>UseCaseAcceptanceTest` Cucumber glue, `<UseCaseName>UseCaseFixture` and `<Capability>Fixture` fixtures, `<UseCaseName>ControllerTest` REST slice tests; method names describe the behavior | `rollsBackTheWorkAndThePositionTogetherWhenAStatementFails` |

Spelling is American English for everything a client sees (`canceled`,
`color`); prose may differ.

## Enforcement

* API: the Spectral ruleset of
  `build-the-rest-api-foundation-with-openapi-and-a-java-client` (case,
  units, imperative custom methods, reserved words, `max` limits).
* Scenario IDs and specification layout: `SpecificationLayoutTest`.
* Use-case and test naming: ArchUnit (`enforce-architecture-rules`, ADR-17).
* Domain services and repositories: `DomainModelArchitectureTest` (ADR-19).
* Building blocks and controllers: `HexagonalArchitectureTest` (ADR-20) and
  `ThinRestControllerArchitectureTest` (ADR-21).
* Glossary terms and Java types: `DomainModelSynchronizationArchitectureTest` (ADR-18).
* Canonical model ownership: review the Code Mapping and module API; a type
  duplicated only for visibility or adapter convenience is a defect, not a
  new model element.
* A rule that becomes code-checkable later gets its test through
  `enforce-architecture-rules`, traced to `dsn~naming-conventions~1`.

> **Domain classes (ADR-41):** a domain class that holds a business rule (a decision, a derived value, a validity, a
> state transition) is specified by a dom item, `dom~<domain-class>~1` in
> `doc/design/domain/<context>/domain/<domain_class>.md`, with one scenario per rule in `<domain_class>.feature` beside
> it, proven by `<DomainClass>DomainAcceptanceTest` in the class's own test package, on domain objects, without Spring;
> follow `specify-domain-classes`. A rule a client sees through a use case keeps its use-case scenario too, and unit tests
> stay for technical details.
> Names: the item `dom~<domain-class>~1` (the class name in kebab case), its files `<domain_class>.md` and
> `<domain_class>.feature` (snake case), its scenarios `scn~domain-<domain-class>_<rule>~1`, and its glue
> `<DomainClass>DomainAcceptanceTest`.

> **Requirements, threats, and decisions (`AGENTS.md`):** no decision and no threat is created out of nowhere. A
> requirement (`req~`) lives in its bounded context, a product-wide one in `doc/design/domain/requirements/global/`, a
> security one that no context owns in `doc/design/domain/requirements/security/`; it covers its feature and needs
> `scn`, plus `dsn` and/or `thrt` when one covers it. A constraint (`constr~`) is a root item that covers nothing and
> needs `dsn`. A threat (`thrt~`, in the security assessment, ADR-163) covers what it endangers (a security
> requirement, a constraint, or an ADR) and needs `dsn`. A decision (`dsn~`, an ADR) covers at least one requirement,
> constraint, threat, or broader ADR, from the start, even while proposed; promoted to `draft`, it needs `utest` or
> `itest`, and `impl` only where production code carries it, never as a placeholder. Every covered item lists the covering type in its `Needs`, also a proposed ADR;
> ADR chains have no cycle (ADR-166). Behavior a client sees is always a requirement with scenarios; code and test tags never point at a `req~`.

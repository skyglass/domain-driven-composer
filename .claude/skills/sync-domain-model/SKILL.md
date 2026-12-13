---
name: sync-domain-model
description: Keep the domain model in doc/design/domain and the Java code the same - update the Code Mapping tables, read what DomainModelSynchronizationArchitectureTest reports, and review by hand what a test cannot see (invariants, lifecycles, ownership, events). Use whenever a change adds or changes a domain type, enum value, record field, port method, event, state, or use case, in every pre-merge audit, and when the user asks whether the model and the code agree.
---

# Keep the domain model and the Java code the same

`doc/design/domain` is the source of truth, and the code must say the same thing
(ADR-18, `dsn~domain-model-synchronized-with-code~1`). Three checks work together:

| Check | What it proves |
|---|---|
| Cucumber (`GatewayCucumberIT`) | the code behaves as the scenarios say; the main evidence |
| `DomainModelSynchronizationArchitectureTest` | documents and Java types name the same things, in both directions |
| The review below | what a test cannot see |

Its place in a feature: step 4 of the reconciliation sequence (`implement-issue`), after the scenarios, the domain
documents (`reconcile-domain-model`, `reconcile-diagrams`), and the acceptance tests (`reconcile-acceptance-tests`) are
reconciled. The code then follows all three: every scenario is green through the use case its `@When` calls, every
domain rule the scenarios show lives in an aggregate or domain service (ADR-19), and every new type has its Code Mapping
row.

## When the code or the model changes

Change the documents in the same commit as the code:

1. **Name it first** with the `naming` skill.
2. **Update the context's documents:** `glossary.md`, `model.md`,
   `entity_model_relationship.md`, and `use_cases.md`
   (`doc/design/domain/README.md`, "Where something new goes").
3. **Update the Code Mapping table** in the context's `model.md`:

   ```text
   | Model element | Java type | Status | Attributes outside the type |
   | JOURNAL_ENTRY | `io.github.skyglass.ddc.gateway.journal.domain.JournalEntry` | IMPLEMENTED | position |
   ```

   * A planned element is `PLANNED`, with the type name it will have. The issue that
     implements it switches it to `IMPLEMENTED`.
   * "Attributes outside the type" lists documented attributes that are stored elsewhere,
     not in the record.
   * Mark the type with its building block (ADR-42, `design-domain-architecture`, "Where each thing goes"): the
     jMolecules annotation, or `@ApplicationService`, `@DomainService`, or `@ChannelAdapter` of `io.github.skyglass.ddc.ddd`. An
     aggregate root or entity declares its `@Identity`: the identifying field, or for a composite identity an
     `@Identity` method returning a key value object (`SchemaClientKey`, `ConfigurationSettingKey`), which gets its own
     Code Mapping row. An adapter is `@PrimaryAdapter` when it calls a use case and `@SecondaryAdapter` when it
     implements a port.
4. **Run the test:**

   ```shell
   ./mvnw test -Dtest=DomainModelSynchronizationArchitectureTest --projects ddc-gateway -am -Dsurefire.failIfNoSpecifiedTests=false
   ```

   If the Code Mapping or module boundary changes a C4 code view or its C4
   evidence-map row, also run `C4ArchitectureDocumentationTest`. The
   pre-commit hook runs the C4, domain, process/use-case, scenario-layout,
   and end-to-end synchronizers plus the root OpenFastTrace trace when their
   documents, code, or test sources are staged.

5. **Decide who is right for each difference it reports.** Fix the side that is wrong; never
   silence the check by listing an attribute as outside the type when it should be in it, or
   by adding an example value to `EXAMPLE_VALUES` when it is a state.
6. **Keep one canonical type per concept.** Before adding an enum, value,
   state, or failure classification, find its glossary term, Code Mapping
   row, and owning module. Reuse the owner's published type within that
   module and across module boundaries. Create a second type only when its
   qualified glossary term, lifecycle, or meaning is materially different;
   document the distinction and mapping explicitly.

### From the model to the annotated code (ADR-82, ADR-122)

The composer generates the annotated shape from `model.md`; the developer writes only the rules in the subclass. Each
timeline piece of `event_storming.md` has one place in the model and one annotated form in the code:

| Timeline piece | `model.md` | Generated or annotated code |
|---|---|---|
| Domain event | Events table, with version and channel | event record; `@EventSourcingHandler` in `<Aggregate>Base` |
| Command with its actor | Commands table | command record with `@TargetAggregateId`; abstract `@CommandHandler` |
| Aggregate | Aggregates table | `@Aggregate` `<Aggregate>Base`, `@AggregateIdentifier`, `@AggregateMember` and `@EntityId` for entities, `@Aggregate(snapshotEvery)` |
| Policy over several aggregates and transactions | Processes table, kind "process manager" | `<Process>Base` with `@ProcessManager`, `@StartsProcess`, `@ProcessEventHandler(associationProperty)`, `@EndsProcess` |
| Policy that reacts to every event of a channel | Processes table, kind "event processor" or "channel consumer" | handler base with `@ConsumerGroup`; `@SkipOnReplay` when the effect is outside the database |
| Deadline | Actors table | `@DeadlineHandler` (ADR-112) |
| Actor host settings | Actors table | `@EventSourcedActor`, `@ActorSettings`, `@ActorMessageHandler` (ADR-119) |
| Read model | Point in time column, typed views | generated current, history, and typed-view tables (ADR-108, ADR-109) |
| External system | Bounded Contexts table, "Reacts to" | hand-written translator in `adapter/in/<source>` (ADR-124) |
| Domain service | `model.md`, domain services | `@DomainService` class, stateless, no infrastructure |
| Bounded context | Bounded Contexts table | module and package, its own schema (ADR-126), its Event API slice (ADR-123) |

A Code Mapping row exists for every generated base and for the developer's subclass.

### Required scenario-and-rule synchronization

For every changed or recovered executable Gherkin scenario or structured
business rule, reconcile all of these before calling the model aligned:

* `glossary.md`: every actor, aggregate, value, state, field, and verb uses
  one glossary term with no undocumented synonym;
* `model.md`: aggregate ownership, identity, properties, collection item
  types, nullability/immutability, lifecycle, invariant, and Code Mapping;
* `entity_model_relationship.md`: aggregate/entity/value relationships and
  cardinalities, plus its Mermaid text alternative and review question when
  the relationship changes;
* `use_cases.md` and the use case's `scenarios.feature` files: the same actor outcome, starting and
  resulting state, use-case name, failure, and rule; and
* Cucumber fixtures and steps: a Given establishes and observes a legal
  starting state, a When invokes the public use case, and a Then observes the
  resulting state or returned outcome.

Every Gherkin scenario covers exactly one requirement and exactly one use case:
the `req~` and `uc~` items named by its requirement/use-case folder. A process
step scenario has one responsibility. When behavior proves another requirement,
split it into a separately identified scenario in that requirement's
`<use-case>/scenarios.feature` file; never add a second `# Covers: req~…` line.
`SpecificationLayoutTest` enforces this rule.

For every property that refers to another aggregate, resource, or external
identity, also reconcile its target type, field name, optionality, and failure
semantics across those artifacts. A static reference names its target and uses
that target's canonical identifier type (for example `authorId`); a dynamic
reference has both `<target>Id` and `<target>Type`. Decide and document whether
the target may be absent, deleted, moved, unauthorized, or merely unavailable
when the reference is used. Do not hide that choice behind database foreign-key
behaviour or an ORM relation. If a model embeds a copied foreign value instead
of an identity, name it as a copy/snapshot/read model, identify its source of
truth, freshness/consistency limit, update direction/event, removal condition,
and owning backlog item. A copy never silently becomes a strongly consistent
foreign aggregate.

Treat a discrepancy as a model gap. Resolve it by changing the canonical
domain documentation or by explicit refactoring; do not make a fixture,
Gherkin phrase, or diagram silently disagree with the model.

### Required singleton-sub-resource synchronization

Before documenting a property as a singleton sub-resource, record why a
normal property is inadequate: disproportionate size/complexity, distinct
security policy, or materially different volatility/write contention. Do not
split merely because persistence or code has a separate class/table.

Synchronize its parent relationship in `model.md`,
`entity_model_relationship.md`, `use_cases.md`, OpenAPI, and Gherkin:

* it has one non-singleton parent, a derived identity/resource path, and
  exactly one instance per parent;
* it appears with the parent in a useful documented default state, has no
  independent create/delete/list operation, and is read/updated by its own
  identity;
* parent deletion, soft deletion, and long-running deletion remove it only
  when the parent is actually removed; a reset restores its documented
  defaults atomically when reset is offered;
* parent and singleton cannot be changed atomically, so scenarios state the
  consistency, retry, and failure behaviour; and
* its own access policy, concurrency token, and Code Mapping are explicit if
  they differ from the parent.

If these rules are not true, model a regular child collection/resource or a
property instead. Do not label a persistence table or nested implementation
object a singleton sub-resource simply to make a diagram look tidy.

### Required association-resource synchronization

For a many-to-many relationship, document an association resource only when
the relationship itself has a domain name, lifecycle, metadata, access policy,
or independently addressable behaviour. Record the following in the glossary,
model, relationship diagram/text alternative, use case, OpenAPI (if external),
and Gherkin:

* the association's domain name, its two canonical ID references, cardinality,
  and which metadata belongs to the relationship rather than either endpoint;
* an invariant that the ordered/unordered endpoint pair (as the domain
  defines it) occurs at most once, plus the duplicate-create outcome;
* immutable endpoint references after creation, allowed metadata updates, and
  the delete/recreate transition needed to change an endpoint;
* list/filter behaviour and any read-only alias collection; and
* the deliberate behavior when an endpoint is deleted: restrict with a typed
  precondition failure, or allow an explicitly observable dangling reference.

Do not turn a relational join table, duplicated collection, or convenience
alias into a domain aggregate without that evidence. A database cascade or
foreign key is implementation detail, not the documented integrity policy.
Native test fixtures, persistence associations, and endpoint collections are
only candidates for an association resource. The domain model must either
adopt the relationship with the evidence above, map it to another domain
concept, or retain an explicit model gap; matching table or fixture shapes do
not decide aggregate ownership.

When the relationship has only existence and no association-owned metadata or
lifecycle, consider an **implicit association** instead. Document the one
managing aggregate, associated canonical ID, add/remove use-case commands,
managed list and any read-only reverse alias, endpoint-deletion behavior, and
the condition that would require promotion to an association resource. Under
ADR-26, add/remove retries are successful no-ops when the requested relation
already has the requested state. Gherkin proves add, remove, lost-response
retry, and the chosen endpoint-deletion behavior.

### Required polymorphic-resource synchronization

Before consolidating variants into one polymorphic resource, establish that
the actor needs one combined list and that all standard-method behavior,
authority, lifecycle, and failure semantics are genuinely shared. A common
Java base type, test fixture, DTO, table, or word is only a candidate; retain
separate resources when their behavior can evolve independently.

For an adopted polymorphic resource, synchronize the immutable `kind`, common
properties, kind-specific required properties, validation/ignored-input rule,
lifecycle, unknown-kind compatibility, list/filter behavior, and Code Mapping
across glossary, model, relationship diagram, OpenAPI, and Gherkin. Model the common resource and its kinds, not a generic API
method that accepts arbitrary resource identities. Each kind needs scenarios
for creation, list inclusion, its valid data, invalid missing required data,
and irrelevant-field behavior.

Before adding a model element, rediscover the actor outcome and actual
business process with the affected domain and operational people. Separate a
business rule from an accidental constraint of the current API, schema,
framework, or deployment. Record a material unconfirmed statement as an
assumption with a confirmer and consequence; do not promote it into a domain
invariant merely because it exists in today's implementation.

Place a concept by cohesive behaviour and ownership, not by its table, UI,
or a shared noun. A context owns the use cases that create or change a
concept; another context receives its ID, event, or published-language view,
not its aggregate object. A shared-kernel value is truly shared only when its
meaning and lifecycle are the same everywhere. If the contexts use the same
word differently, give each a qualified local term and model. For a
real-world object, document its valid states, transitions, and reconciliation
rule; for concurrent or negotiated work, document conflict, authority,
agreement, and timeout behaviour rather than forcing it into a linear flow.

## Recover an acceptance specification from a native executable test

Use the `translate-native-test-to-gherkin` workflow for an eligible functional
test. Recover the actor-relevant setup as a reusable Cucumber Given fixture,
the public/application-boundary call as When, and the observable result or
state assertion as Then. Given must establish and observe a legal starting
state; it may not reimplement an aggregate invariant. Preserve ordered
transitions as separate Given/When/Then groups when the test makes more than
one material public call. Architecture, adapters, probes, migrations, security
scans, and helper-only tests remain narrow technical evidence rather than
Gherkin scenarios.

When extracting, splitting, or moving a model, compare the actual and target
at each slice: glossary, context map, aggregate boundary, Code Mapping,
Gherkin, events, data storage, APIs, implementation, and tests. A temporary
duplicate or compatibility bridge must name the authoritative owner, the
synchronization direction/event, consistency limit, removal condition, and
owning backlog issue. Prefer small expand-and-contract slices that compile
and test after every step. Update the target model when evidence shows it was
wrong; the documents do not exist to defend an obsolete design.

## What the test checks

* Every Spring Modulith module is one bounded context of `context_map.md`, with the same display
  name and a directory in `doc/design/domain`, and every context is a module.
* A module's `allowedDependencies` are exactly the relationships in `context_map.md`.
* An `IMPLEMENTED` type exists in the context's module; a `PLANNED` one does not exist yet.
* Every public type in a module's API and `domain` packages has a row, except exceptions.
* Every element of a row is defined in the context's documents or the shared kernel.
* The attributes of an entity table equal the components of its record, and an enum attribute
  lists exactly the enum's constants.
* Every enum constant is documented, and every port method is named.
* Every published event has a row, and every consumed event is published by a context.
* Every state named alone in a scenario (`"HALTED"`) is documented.

`ApiModelArchitectureTest` also fails when a field of an API record is not a term of the domain model or the
API style guide (ADR-22): add the term to the right glossary, or rename the field.

## The review a test cannot do

* **Self-hosting (ADR-77, ADR-95):** every model element of the gateway that holds state or a lifecycle is an
  event-sourced aggregate with its commands, events, and failures in `model.md`. Its Code Mapping names the generated
  repository, and its dead letters are aggregates too. A row named `...Table`, `...Registry`, or `...Status` that is
  updated in place is a finding.


Run this in the pre-merge audit (`merge-current-pr`, step 7) for the contexts a pull request
touched, and report each difference with a concrete failing scenario:

1. **Invariants:** for each invariant in `model.md`, find the code that enforces it and the test
   that proves it. An invariant without either is a gap.
2. **Lifecycles:** compare each state and transition in `model.md` with the code. Can the code
   reach a state or make a transition the model does not have, or the reverse?
3. **Aggregate boundaries:** does a use case change two aggregates in one transaction? Is a value
   that the model calls immutable changeable? Does each aggregate root and entity of `model.md` carry the jMolecules
   marker the model gives it, with the identity the model names (`JMoleculesArchitectureTest` checks that an identity
   exists, not that it is the right one)?
4. **Domain logic in the wrong place:** a domain rule in a use case or a controller belongs in the
   aggregate or a domain service (ADR-19).
5. **Vocabulary:** do Java names use the glossary's words, with no synonyms? A term in the code
   that is missing from the glossary is a gap.
6. **Events:** does each event carry only what its consumers need, with no SQL text or
   parameters? Do the diagrams in `use_cases.md` match who publishes and who consumes?
7. **Executable scenarios:** is an implemented use case still `@pending`, or does a scenario stay
   `@pending` without a backlog issue that owns it?
8. **Failure paths:** does each failure in `use_cases.md` have a scenario, and does the code raise
   that failure?
9. **Canonical types:** does one glossary concept map to one canonical Java
   type, or is an internal/helper enum duplicating an API/domain type? Replace
   the duplicate with the canonical type unless the documents explain a real
   semantic distinction.
10. **Cucumber acceptance scenarios:** does each Given establish and observe
    legal state, each When invoke its public use case, and each Then observe
    the documented actor outcome? A reusable fixture may compose legal states
    but may not reimplement an aggregate invariant.

Update the documents or the code for what is clearly wrong; ask the user when it is a decision.

## Domain-diagram communication

Apply `.agents/skills/design-readable-diagrams/SKILL.md` when a domain,
entity-relationship, EventStorming, or use-case diagram changes. It supplies
the shared readability and Mermaid-rendering rules; this skill owns model/code
synchronization.

Draw each domain diagram for a named audience and a single question. An ER
diagram helps developers, architects, and data reviewers agree on entities,
attributes, and relationships. An EventStorming or use-case flow helps domain
experts, product people, and technical translators agree on behaviour. A
process diagram helps a persona, owner, or operations reviewer agree on an
end-to-end outcome. State the context or process in the title and make clear
whether the reader is being asked to validate vocabulary, a lifecycle, a
handoff, or a decision.

Never mix those abstraction levels to make one "complete" picture: do not
put Java classes in an ER diagram, entity attributes in an event flow, or the
internal tasks of several bounded contexts in one domain process. Use the
global documents for cross-context relationships and one context's documents
for its internal model. Split a diagram when the audience needs a different
level of detail.

Make related diagrams consistent and easy to navigate:

* Use the exact glossary name for every actor, aggregate, entity, event,
  state, and use case. Relationship labels are verb phrases read left to
  right; event names stay facts in the past tense.
* Give the same element the same label in its model table, ER diagram,
  EventStorming diagram, Gherkin scenarios, and Code Mapping row. Link a
  use-case table row to every `scenarios.feature` of the use case
  (`SpecificationLayoutTest`, ADR-9); link a domain process to its caller
  and its published or consumed event.
* A child diagram names the aggregate, use case, or process it expands, and
  links back to its parent context or global view. Repeated shared-kernel
  terms keep their identity and meaning.
* Render the diagram and ask a representative reader whether they can tell
  its scope, its deliberately hidden detail, and the rule or outcome they are
  meant to validate. Parsing or an architecture test alone cannot prove this.

Use colour only to express an explained domain category or state; never assign
a different colour to every entity, event, or actor, and never rely on colour
alone to distinguish a state or relationship. Preserve whitespace and use
containment boxes only for a real aggregate or bounded-context boundary. A
deeply nested diagram usually combines an ER model, a process, and an
implementation view that should be separate.

Arrange relationships to avoid crossings and arrows passing over nodes. Split
the view when the reader cannot identify a relationship and its label at a
glance. Keep node labels as terms or short verb phrases, and put attribute
lists, cardinality explanations, business rationale, and examples in the
model table or linked text where they are easier to scan. Notes are an
exception for indispensable clarification, not a place to hide all omitted
detail.

### Make a domain diagram accessible

Do not encode a domain concept only with a sticky-note colour, border, or
icon. Each entity, event, command, actor, state, and relationship has its
glossary label, and a shape, stereotype, or direct label that remains useful
in grayscale and to a colour-vision-impaired reader. Use high-contrast text,
connectors, and patterns; test custom palettes against WCAG contrast guidance
and grayscale before use. In prose, identify an element by its name and kind,
not by its colour.

Add a focused legend when the diagram uses EventStorming, ER, BPMN, or other
notation that the intended audience may not know. Omit it only when direct
labels make every used convention self-evident. Keep labels close to their
node or relationship and spell out unfamiliar abbreviations.

Alongside an image or rendered Mermaid diagram, write a short text
alternative covering its scope, main actors or aggregates, important
relationships or flow, and the rule it communicates. It supports screen
readers, small screens, print, and reviewers with little diagramming
experience. Render at the size readers receive and seek feedback from the
actual business and technical audience for diagrams used in reviews.

### Tell the domain story from outcome to detail

Introduce a domain diagram with the actor's goal, business outcome, and
bounded-context scope before its entities, events, or code mapping. In a
document, lead from global context map and end-to-end use case to the owning
context, then its use-case/EventStorming flow, then its aggregate or ER
detail. Link each drill-down explicitly. Do not begin a business review with
record fields or an internal event when the reader has not seen the goal it
serves.

For a sequential diagram, put the trigger or actor at the expected reading
start and lay out steps left-to-right/top-to-bottom for this project's English
documentation. Number or mark a start only when the intended order would
otherwise be ambiguous. A state/lifecycle diagram makes initial and terminal
states explicit. An ER diagram uses its layout to show containment or
ownership, not an implied execution order.

Each arrow has one directed meaning: a command causes an action, an event is
published to a consumer, an entity refers to another aggregate by ID, or a
process hands work to another context. Label that meaning in the arrow's
direction. Model the reply, compensating action, or consuming event as a
separate relationship; do not replace several facts with a bidirectional
line.

### Choose domain notation deliberately

Use the established notation for the question: ER notation for entity and
attribute relationships, EventStorming for domain events and use-case flow,
BPMN-style Mermaid for persona and domain processes, and Gherkin for
executable examples. Do not use a UML class diagram merely because Java
implements the model; the Code Mapping table and architecture tests provide
that code-level evidence. Keep model structure and behaviour in separate
views with one reason to change.

Do not derive domain model elements from ArchUnit, static analysis,
performance, security, migration, or other technical/non-functional tests.
Those tests instead provide narrow evidence for the owning quality
requirement, constraint, or ADR.

Icons, coloured sticky notes, and symbols are optional visual reinforcement,
never the definition of a domain concept. Every one has a glossary label;
state its meaning and source/version when a technology or vendor icon is
genuinely needed. Follow the audience's expected notation, and describe any
local simplification or variation in a focused legend rather than silently
changing what a familiar shape or line means. Keep symbols, fonts, colours,
and relationship styles consistent across the context's diagrams.

### Compose an honest, legible domain view

Render the diagram for its documented medium and verify that the complete
view is readable without shrinking text to fit a portrait page or a small
screen. For a necessarily large model, give a global overview and linked
aggregate, use-case, or process views that repeat enough context to stand on
their own. Use one stable Mermaid style for reviewable documentation; clearly
mark workshop sketches as provisional rather than letting their style suggest
an approved model.

Keep equivalent aggregates, actors, and events at comparable visual size. Do
not imply importance, volume, sequence, or ownership from size or proximity
unless that claim is intentional and explicitly labelled with its source.
Use a common scale for comparisons, state a changed scale, and put lifecycle
or execution order only in the diagram type that represents it.

Align related elements, leave whitespace between conceptual groups, and use
approximate balance to make the primary relation easy to find. The goal is
not decoration: it is to prevent an arbitrary layout from being read as a
business claim.

### Write domain documentation for its reader

Use simple, direct language in model text, diagram labels, scenarios, and
captions. Prefer a precise active verb (for example, "the client submits" or
"the log records") over an abstract or passive phrase. Keep sentences short
and paragraphs focused on one claim. Avoid idioms, unexplained jargon, and
synonyms that blur a ubiquitous-language term.

The context glossary is the authority for domain vocabulary. Define an
unfamiliar acronym on first use and add recurring acronyms to the glossary;
then use one chosen form consistently. Explain a technical term needed by a
business reader, but do not replace a carefully agreed domain term with a
more familiar but different one.

Structure a model or use-case document from outcome to evidence: start with
the actor goal or business rule, then scope, intended audience, and what the
reader must decide or validate; follow with supporting aggregates, flows,
and scenarios; finally link to implementation and test detail. State
non-scope and prerequisites when they prevent a likely misunderstanding.

### Review a domain model as a two-way conversation

Open a domain-model review with the actor outcome, the rule or decision to
validate, the evidence available, and the answer needed from participants.
Use the diagram to ask open questions about terms, ownership, invariants,
exceptions, and real examples. Summarize a stakeholder's concern before
answering it, and record the resulting change, uncertainty, or follow-up in
the owning specification, ADR, or backlog issue.

Include domain experts, delivery, operations, and technical people whose work
the model affects, especially those likely to expose a different perspective.
Treat disagreement as evidence to investigate, not a delay to overcome.
Distinguish observed business facts and executable examples from assumptions,
inferences, and preferred designs to reduce confirmation bias and groupthink.

Do not read agreement from silence, wording style, or nonverbal cues. Give
participants a written and visual route to contribute, define unfamiliar terms
before asking for a decision, and allow time for asynchronous review across
languages, cultures, and time zones. Record the agreed model rather than
personal judgments about contributors.

### Make a domain argument trustworthy

Connect each domain claim to its requirement, glossary term, Gherkin scenario,
and the narrowest evidence that proves it. Cite external domain rules and
research near the assertion they support, including version, date, and
applicable conditions where relevant. A concrete user story or failure story
can make a model memorable, but label it as an example and do not let it stand
in for a requirement, measurement, or executable scenario.

State assumptions, uncertainty, missing evidence, and residual business risk
plainly. Do not turn a preferred model into a fact with vivid language or an
unqualified success story. When choosing between model or process options,
link the ADR or backlog decision that records criteria, alternatives,
consequences, and counterarguments, so a reader can follow and challenge the
reasoning.

> **Domain classes (ADR-41):** a domain class that holds a business rule (a decision, a derived value, a validity, a
> state transition) is specified by a dom item, `dom~<domain-class>~1` in
> `doc/design/domain/<context>/domain/<domain_class>.md`, with one scenario per rule in `<domain_class>.feature` beside
> it, proven by `<DomainClass>DomainAcceptanceTest` in the class's own test package, on domain objects, without Spring;
> follow `specify-domain-classes`. A rule a client sees through a use case keeps its use-case scenario too, and unit tests
> stay for technical details.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.

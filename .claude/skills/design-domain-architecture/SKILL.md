---
name: design-domain-architecture
description: Place code in the domain-driven, hexagonal structure of a module - domain model (aggregates, entities, value objects, events), factories, domain services, repositories, application services (use cases), ports, adapters, and thin REST controllers. Use before writing or moving any class in a module, when adding a use case or endpoint, when an architecture test fails, and in reviews.
---

# Domain-driven, hexagonal structure of a module

ADR-20 (`dsn~hexagonal-domain-driven-modules~1`), ADR-19, and ADR-21
(`dsn~thin-rest-controllers~1`) decide this structure, and
`HexagonalArchitectureTest`, `DomainModelArchitectureTest`, and
`ThinRestControllerArchitectureTest` enforce it. Fix a failing rule by moving or
changing the code, never by weakening the rule.

## The layers of a module

```text
io.github.skyglass.ddc.gateway.<module>                 module API: the published language other modules use
  domain                                       the center: depends on nothing outside it
  application
    service                                    <UseCaseName>UseCase, the application services
    port                                       interfaces the application needs
  internal.adapter.<technology>                adapters: postgresql (through the database SPI), journal, ...
  internal.adapter.web                         thin REST controllers
```

Dependencies point inward: adapters use the application and the domain, the application uses the
domain, and the domain uses neither. Other modules see only the module API (Spring Modulith).

The rule holds for the whole dependency network: a `*UseCase`, and everything it reaches, never
reaches infrastructure (`..internal..`, JDBC, web, ANTLR, the shared database classes), not even
through a helper class. The only way out is a port, which an adapter implements.

## Where each thing goes

Markers are jMolecules annotations (`org.jmolecules.ddd.annotation`, `org.jmolecules.architecture.hexagonal`,
`org.jmolecules.event.annotation`), except the three DDD-named ones of `io.github.skyglass.ddc.ddd`, which are meta-annotated with
their jMolecules term (ADR-42).

| Building block | Marker | Where | Rules |
|---|---|---|---|
| Aggregate root | `@AggregateRoot`, with `@Identity` | `domain` (module API if other contexts read it) | one consistency and transaction boundary; no setters; refers to other aggregates by ID; a composite identity is an `@Identity` method returning a key value object |
| Entity | `@Entity`, with `@Identity` | `domain`, inside its aggregate | an identity over time; behavior, no setters; an immutable entity record of a module API is a published snapshot and may carry its aggregate |
| Value object | `@ValueObject` | `domain` or module API | immutable, equal by value, a record when it can be; may have behavior |
| Domain event | `@DomainEvent` | module API | a record named in the past tense; a fact; no SQL text or parameters |
| Factory | `@Factory`, `<Name>Factory` | `domain` | stateless; used when creating a valid aggregate is too complex for its constructor |
| Domain service | `@DomainService` (jMolecules `@Service`), `<Name>DomainService` | `domain` | stateless; a rule spanning aggregates that belongs to none of them; no infrastructure |
| Repository | `@Repository`, `<Aggregate>Repository` | `domain`, implemented by an adapter | an interface per aggregate that loads and saves it whole; not a table access object |
| Application service | `@ApplicationService` (jMolecules `@Application`), `<UseCaseName>UseCase` | `application.service` | one use case; coordinates, holds no domain rule; handles transactions and access checks |
| Port | `@Port` | `application.port`, or the module API for a module's own API | an interface in the language of the domain |
| Secondary adapter | `@SecondaryAdapter` | `internal.adapter.<technology>` | implements a port for one technology; translates and holds no domain rule (anti-corruption layer) |
| Primary adapter | `@PrimaryAdapter` | `internal.adapter.<technology>` | drives the application by calling a use case, for example a leader job; one that serves a client channel is a channel adapter |
| REST controller | `@RestController`, `<Name>Controller` | `internal.adapter.web` | thin, see below |
| Other client channel | `@ChannelAdapter` (jMolecules `@PrimaryAdapter`) | `internal.adapter.<technology>` | calls use cases only, no domain type or port (ADR-27) |

## Thin REST controllers

The HTTP shape of an endpoint comes from the `design-rest-endpoint` skill.

A controller holds the API, its annotations, and the delegation to one use case per endpoint. So:

* its only fields are final use cases, and it depends only on use cases, API types of
  `io.github.skyglass.ddc.gateway.model`, and web annotations, never on the domain, ports, or adapters;
* every method is a public endpoint: no helpers, static methods, or lambdas;
* an endpoint calls exactly one use case method, and nothing else except response building from
  `org.springframework.http`;
* an endpoint has no `if`, loop, `switch`, or `try`. Error mapping belongs to the global exception
  handler (`handle-api-errors-with-a-global-exception-handler`), and a decision belongs in the use
  case or the domain.

## One module per subdomain

Do not add a package level for a sub-area with its own model. Plain packages that tidy one model
(`domain.lease`) are fine, and activities group use cases in the specifications. When a context grows
two languages (one word with two meanings, aggregates that never meet, different reasons to change,
or different failure behavior), split it into two top-level modules, each with its own directory in
`doc/design/domain`.

## The API model at the boundary (ADR-22)

There is one domain model. The records of `ddc-model` are its published contract, in the same
words, and not a second model:

```text
REST / client / tests -> API record -> UseCase -> domain objects -> repository adapter -> SQL
```

* A use case's public methods take and return API records and JDK types, plus values from the token
  (such as the producer) as separate parameters. It converts at its first line and never exposes a
  domain type.
* The domain, module APIs, and outbound adapters never use the API model.
* A repository adapter builds domain objects directly from its result set, with a private row record
  only if a query needs one. Having no ORM makes this cheap; it is no reason to share classes.
* API records are immutable, have no logic, and name fields with terms from `doc/design`.

## How they relate

* One domain has subdomains. A subdomain is one bounded context, one Spring Modulith module, and one
  directory in `doc/design/domain`, and its `allowedDependencies` are the context map's relationships.
* One aggregate belongs to one context. A use case method saves at most one aggregate; others follow
  through events. Aggregates refer to each other by ID, also inside collections.
  A static reference is named `<target>Id` and has the target's canonical ID
  type; a dynamic reference pairs `<target>Id` with `<target>Type`.
  Document whether a reference may become missing, deleted, moved, or
  unavailable. Do not make deleting a target fan out through referencing
  aggregates merely to preserve an object graph.
* A REST singleton sub-resource is not automatically a separate domain
  aggregate. Model its parent ownership, derived identity, default state,
  independent access/update reason, and parent-coupled deletion explicitly.
  Its separate API representation must not create a second writer or permit
  an atomic parent-plus-singleton mutation unless the domain boundary says so.
* A many-to-many association is an aggregate/entity only when the relationship
  itself has behavior, metadata, or an independent lifecycle. Its two endpoint
  identity references are immutable after creation, and the aggregate/domain
  service enforces one association per endpoint pair. Do not model both
  endpoint collections as independently writable sources of truth.
  Persistence join tables, fixture collections, and native API relationship
  shapes are candidates for this model, not proof of it: document their
  mapping, adaptation, or a model gap before choosing aggregate ownership.
* When a many-to-many relationship has only existence, no relationship-owned
  metadata, and one clear domain authority, keep it implicit in the managing
  aggregate as canonical associated IDs. The managing aggregate/domain service
  owns idempotent add/remove operations; a reverse collection is a projection,
  never a second writer. Promote it to an association aggregate when metadata,
  history, access policy, or an independently addressable lifecycle emerges.
* Model variants as one polymorphic aggregate/resource only when one actor
  list and one lifecycle genuinely apply to all of them. The aggregate owns
  an immutable `kind` and validates the fields meaningful for that kind; a
  common Java interface or inheritance tree is not enough evidence. Keep
  variant-specific domain behavior inside the aggregate/value objects, and do
  not introduce a generic application method that dispatches arbitrary
  resource types.
* Outside the domain, inner entities are reached only through their aggregate root.
* An aggregate in `domain` has one repository; a port's signature speaks only the domain's language.
* Only the domain and application call domain services, and only application services are
  `@Transactional`.
* Adapters do not call each other. Controllers, schedulers, and event listeners are inbound adapters:
  each entry point delegates to one use case and decides nothing.

## Deciding where logic goes

1. Is it a rule of one aggregate? Put it in that aggregate or entity.
2. Does it calculate on a value? Put it in the value object.
3. Does it span aggregates? Use a domain service.
4. Does it build a complex aggregate? Use a factory.
5. Is it coordination, such as loading, calling, saving, or publishing? Put it in the use case.
6. Does it name a technology? Put it in an adapter, behind a port.

If a use case grows an `if` about business data, ask whether that rule belongs in the domain. One
transaction changes one aggregate; several aggregates change through events.

## State, caches, and clients of other systems (ADR-51)

Before writing a field, a cache, or a call to another system, ask:

1. **Is it a constant of an immutable type?** Only then may it be `static`: a primitive, a `String`, an enum value,
   `List.of`/`Set.of`/`Map.of`, a `Pattern`, a `Duration`. An array is not one: return it fresh from a method.
2. **Does it change, or outlive one call?** State, a cache, a counter, a throttle, or a registry is an instance field of
   a bean that Spring creates; if a static method needs it, it takes the bean as a parameter (as `MessageTranslator`
   takes the `DomainSchemaCache`, which holds the published schema of Rewind Bank and is rebuilt from its events).
3. **Does it reach another system** (PostgreSQL, Keycloak, HTTP, a file service)? Then it is a bean built in a
   `@Configuration` from the settings, and every class that needs it gets it injected. Inside a module it is a secondary
   adapter (`@SecondaryAdapter`) in `..internal.adapter..` behind a port (`@Port`); shared connection support that every
   module uses stays in the root package as an interface and beans without markers, because a root subpackage would
   become a module (as the SPI's `SqlDialect` with the plugin's `PostgresqlDialect`, and `TokenValidator` with
   `KeycloakTokenValidator`, next to `ConfigurationDatabaseSettings`). A value type, such as Rewind Bank's `AccountId`
   or a `SubscriberReference`, says what or where something is and never reaches out itself.
4. **Must it exist before other beans?** Make those beans depend on it (a constructor or `@Bean` parameter); never fill
   a static holder from an `ApplicationContextInitializer` or a static setter.
5. **Can two application contexts share it?** The integration tests start several in one JVM; static state leaks
   between them, a bean does not.
6. **Does it still work with several instances (ADR-52)?** The gateway must scale horizontally, even in a milestone
   that runs one instance. A cache or an instance field is never the only source of truth: the truth lives in the
   events, the configuration database, or the system that owns it (Keycloak, PostgreSQL), and every instance can
   rebuild its cache from there. A change one instance makes must reach the others (as a `SettingChanged` event in the
   configuration database, which every instance applies to its own lifecycle); a job that must run once runs on the
   leader (as the fill of Rewind Bank's `account_pit`, ADR-29); a limit,
   counter, or lock that must hold across instances is kept where all of them see it. When a solution is built for one
   instance only, say so, and show the path to several in the design and the backlog.
7. **Model it with several instances, then test it (maintainer, 2026-12-01).** For every scenario, walk it through
   with two or more instances doing the same thing at the same moment: two instances starting at once, writing the
   same database, recording the same version, answering the same retry, refreshing the same cache, or running the same
   job. Write down what each instance sees, then write an integration test that does exactly that on the real system:
   two repositories, processors, or use cases in parallel threads (or two application contexts) against one
   PostgreSQL or Keycloak, asserting the end state (every event stored once, every version unique, both see the same
   state, nothing lost). Probe first when the behavior of the real system is unknown, and record a surprise with
   `document-database-issue`. Rewind Bank's examples:
   * `keeps-the-total-of-parallel-transfers`: two `bank-app` instances run 10,000 random transfers, and the total of
     all balances is unchanged and every state equals the replay of its events;
   * `refuses-a-concurrent-change-of-the-same-account`: two instances withdraw from `acc-42` at version 3, one is
     saved as version 4, the other is refused with a stale expected version and retried;
   * `shares-the-account-summary-across-instances`: two `account-summary` processors claim segments, and each event
     is handled once, in order within its account.
   
   Every instance receives every journal event
   (ADR-47), so classify each reaction: this instance's own state (every instance reacts), work that must happen once
   (leader only), or shared state (only a conditional, idempotent write: an expected version, an idempotency key). A
   reaction that changes shared state unconditionally on every instance is a duplicate action waiting to happen.

## Build it as a client of the gateway would (ADR-77, ADR-95)

The gateway is built from specification to deployment exactly the way a client application is built with it: it eats
its own dog food. Before placing any state or lifecycle, answer these questions:

1. **Is it state of the gateway?** Examples: a setting, a subscriber, the reference role, a lease, a durable
   operation, a published domain schema, a parked transaction. If so, it is an event-sourced aggregate of its module,
   specified in the module's `model.md` and generated by the composer:
   * its commands, events, and `<Aggregate>Base`;
   * its repository, its event, state, and link tables in the configuration database.
   
   A hand-written table, an in-memory registry, or a mutable row that is updated in place is wrong.
2. **Does it have a lifecycle?** If it moves through states (pending, running, failed, parked, retried, done), every
   transition is an event. The current state is derived, and the lifecycle can be travelled back in time
   (`replay(id, upTo)`) and replayed after a fix.
3. **Can it fail and wait for someone?** A failed transaction, a refused message, an undeliverable channel event, or
   a job that gave up is a **dead letter**. It is an event-sourced aggregate (`DeadLetterParked`, `DeadLetterRetried`,
   `DeadLetterDiscarded`), never a log line or a flag. An administrator can list it with SQL, see its history, and
   retry it, and a retry replays the original events through the same handlers. Other business processes on the
   gateway use the same pattern.
4. **Is the configuration database an event log?** Yes. An instance applies the configuration events to its own
   lifecycle: it starts by replaying them and follows new ones (ADR-47, ADR-67). A wrong configuration change is fixed
   by a correction event and a replay, never by an `UPDATE`.
5. **Can it be delivered twice?** Always, so it must take effect once. A handler declares its effect: database
   effects commit with the processed mark, and outside effects take an idempotency key. A producer sends an
   idempotency key. A failure follows the group's retry policy into its dead-letter channel (ADR-115 to ADR-117).
6. **Is everything else derived?** A cache, a view, a metric, or a point-in-time table is derived and rebuildable
   from the events (ADR-94).

When a design cannot follow this rule, write down why in the changeset, and get the maintainer's confirmation before
writing code.

## Contexts that work as microservices (`constr~contexts-work-as-microservices~1`)

The client application and the gateway are not microservices, but each bounded context behaves like one, so it scales,
fails, and evolves on its own:

* **Size:** no smaller than one aggregate with its application and domain services, no larger than one cohesive
  bounded context. If one context's failure would stop two business capabilities, it is too coarse. When unsure,
  start coarser.
* **Own data:** its tables live in its own schema (ADR-126). Another context never reads them; it reacts to the
  context's events or calls its application services.
* **Two contracts:** the Service API is its use cases (the commands of the timeline); the Event API is the events it
  publishes (ADR-123). A published message is a thin projection of the internal event (ADR-125).
* **Anti-corruption layer:** a foreign message, from another context or an external system, is translated in
  `adapter/in/<source>` into the context's own commands, keyed by the source's message ID (ADR-124). The translator
  holds translation only, no business rule.
* **Cloud-native instance:** stateless (ADR-100), configuration from outside, the database as an attached service
  through its plugin (ADR-56), fast start, and claims released on shutdown.

The chapter vocabulary maps onto ours: an event notifier is an aggregate or process that publishes on a channel; a
reactive component is a consumer group's handler or a process manager; the event backbone is the gateway's channels
and outbox (ADR-78); event choreography is a policy that reacts to events (ADR-53).

## Orchestrate or react (ADR-47, ADR-53)

* **Orchestrate** in a use case when the steps need order, completeness, or compensation (the leader's startup
  migrations, the apply).
* **React to an event** between contexts otherwise: the reaction is a policy in the context's `model.md` with its
  reaction kind (own state on every instance, once on the leader, or a conditional shared write), the event is in
  `doc/design/event_api.md`, and the listener's test proves that a repeated event changes nothing.
* **Never rely on the order of listeners:** the policies of one event run in no fixed order; when one must run after
  another, orchestrate them instead (ADR-53).
* **A process step runs at least once and takes effect once (ADR-162):** step events with the diagram's step ID, an
  idempotency key derived from the process, the step, and the iteration, a deadline per waiting step, then retries and a
  dead letter.

## Maintainability first (maintainer, 2026-12-01)

Within the scope of the current backlog issue, the highest goal is maintainability: choose the solution that is better in
the long run (easier to change, more flexible, a cleaner architecture, more robust, reliable, and resilient) even when it
takes more time, and say what the cheaper alternative would have cost later. Never trade this for a shortcut that only
works for one instance (question 6 above).

`StaticStateArchitectureTest` fails on a static field that is not final or holds a mutable type (an array, an atomic, a
`ThreadLocal`, a concrete collection). An immutable collection typed as an interface passes; keep it immutable by
building it with `List.of`, `Set.of`, `Map.of`, or `copyOf`.

## Evolve a boundary without breaking alignment

When a change extracts, splits, or replaces part of a context, preserve the
existing product behaviour until a revised requirement and scenario explicitly
change it. First state the target context, its owner, published language,
invariants, failure/recovery behaviour, and evidence; then compare it with
the actual module, API, domain model, storage, events, and callers. A finding
whose safe route is not known stays a finding. A planned route becomes
dependency-closed backlog slices, each small enough to compile, test, deploy,
and pause independently.

Prefer a modular-monolith boundary before a new deployable. Carve a context
out when its existing behaviour and data are valuable evidence; build a new
context only when the target contract is independently understood and the
loss of hidden behaviour is acceptable. Neither a new package nor a new
service proves a boundary: `allowedDependencies`, public module API,
architecture tests, scenarios, and the context map must agree.

An extraction normally proceeds from behaviour outward: expose or introduce
the target module API and past-tense domain event; move cohesive domain logic
and value objects; then move storage and adapters through ports. Do not let a
new context call an old context's internals or share its aggregate object.
Use an ID, immutable event, or explicitly versioned contract instead. A
temporary forwarder, duplicated read model, schema bridge, or deprecated API
is allowed only with its source of truth, synchronization direction,
consistency boundary, expiry/removal condition, and owning backlog issue
documented. A copied foreign value is a read model/snapshot, never a second
aggregate: name its source, freshness limit, and stale/missing behaviour in
the model and scenario. Delete it once all callers have moved; do not turn a
migration bridge into permanent architecture.

For a rich entity, move only behaviour and state that the target context owns.
For an anemic legacy entity, first identify the service/UI rules that operate
on one aggregate, move them into the aggregate or value object, and replace
generic setters with domain operations that enforce the documented invariant.
Repository interfaces stay in the domain and their implementations stay in
adapters; UI and persistence mechanics never become a reason to merge domain
contexts.

## What a test cannot check

Review by hand: anemic entities that only hold data, domain rules hidden in use cases, adapters that
decide instead of translating, and names outside the glossary. Update the domain documents with the
`sync-domain-model` skill. Name everything with the `naming` skill.

## C4 views and traceable architectural evidence

Apply `.agents/skills/design-readable-diagrams/SKILL.md` before creating or
changing any C4 or arc42 diagram. It supplies the shared communication and
format-specific rendering checks; this skill owns the C4/arc42 decision.

ADR-36 (`dsn~c4-architecture-evidence~1`) makes C4 diagrams and executable
architecture rules complementary evidence. Before changing a person, external
system, deployable, application module, or a code boundary, inspect
`doc/design/c4/README.md` and update the affected view in the same change:

* **C1 context:** people, the system of interest, and external systems. Do
  not put internal modules here.
* **C2 container:** separately deployable processes and their data stores. A
  C4 container is a process, not a Docker container.
* **C3 component:** Spring Modulith application modules within
  `ddc-gateway`. `ModularityTest` generates these diagrams under
  `doc/design/modules/`; never edit generated `.puml` files.
* **C4 code:** use the bounded-context Code Mapping tables and architecture
  tests instead of a hand-maintained class diagram.

### Make a C4 view communicate

Before drawing or changing a view, identify its **audience** and the one
decision, question, or agreement wanted from that audience. Record both in
the view's adjacent documentation or PlantUML description when they are not
obvious from its title. A C1 view normally serves product, security, and
technical stakeholders; C2 serves architects, operators, and developers; C3
serves the people changing that container; C4 code mappings serve developers.
Choose the least technical notation and the least detail that lets that
audience act. Do not make a diagram a catalogue of everything known.

Keep one abstraction level in one diagram. A C1 view contains the system of
interest, people, and external systems—not its deployables or modules. A C2
view contains deployable processes and data stores—not their classes. A C3
view contains components of one named container—not peer containers' internals.
Put a runtime sequence, an ER relationship, or a deployment topology in its
own appropriate view. Split a crowded mixed-level diagram rather than adding
another legend or colour.

Make the drill-down explicit and navigable:

* The system name in C1 is the labelled boundary in C2; the named C2
  container is the subject of its C3 view. Preserve those names, terms, and
  relationship meanings across views.
* Link a child view from its parent and back to its parent or the C4 evidence
  map. Refer to it by its level and scope (for example, "C3: SQL Gateway API
  application modules"), not by an ambiguous filename alone.
* Repeat an external person, system, or data store only when it is needed at
  that level, with the same name and relationship label. Explain intentional
  omissions in the linked text rather than changing its identity.
* Give every relationship a concise verb phrase and retain the C4 legend.
  A reader must not need to remember a colour, abbreviation, or unstated fact
  from another diagram to understand it.

Review the rendered diagram, not only its source: can its intended audience
say what it covers, what is deliberately hidden, and what decision or review
is requested? This is human review evidence; do not try to replace it with
ArchUnit.

### Keep a C4 view legible

Treat visual treatment as meaning, not decoration. Use the standard
C4-PlantUML styles and a small palette only when colour groups a real,
explained category (for example, person, external system, process, or data
store). Never give every component a different colour, and never make colour
or a line pattern the sole way to discover a relationship's meaning. Preserve
high contrast for text and boundaries.

Use boundaries only for a real containment or ownership fact: the system
boundary in C2, a deployment boundary where it is the subject of a deployment
view, or one named container in C3. Do not use nested boxes merely to attach
several classifications; prefer a concise label, stereotype, or adjacent
table. Leave whitespace between groups and split the view if its boundaries
or labels compete with its relationships.

Lay out elements to minimise crossing and avoid a relationship passing over
an element. Prefer separate focused views to a spiderweb. Each relationship
has one short verb phrase placed consistently near its source or in the
middle; move it only when that makes the association clearer. If a crossing
cannot be removed, make the non-intersection unambiguous in the notation or
move one relationship to another view.

Keep element labels to names and short responsibility phrases. Put rationale,
conditions, alternatives, detailed contracts, and relational data in the
linked arc42 text, ADR, table, or note—only when that text is essential to
avoid a wrong reading. Do not relocate every sentence to notes: delete detail
that does not serve the view's one question.

### Make a C4 view accessible

Every semantic distinction must survive grayscale, colour-vision difference,
low-quality projection, and a reader who cannot see the rendered image.
Colour may reinforce a category, but a C4 stereotype, boundary, label, line
style, or symbol must also identify it. Do not refer to "the red component"
in text; name the component and its category. Use a high-contrast palette
and legible type; assess a custom palette against WCAG contrast guidance and
grayscale before relying on it.

Keep the C4 legend whenever notation, styles, icons, or line types need
explaining. For a simple view, direct labels can replace a separate legend;
for a specialised or partial notation, include only the relevant key or an
explicit link to the shared one. A legend never repairs an unexplained
abbreviation or an unlabeled relationship.

Provide an equivalent short text description next to every rendered view:
its scope, system boundary, principal actors or external systems, the most
important relationships, and the intended conclusion. It is the text
alternative for image-only readers and a useful small-screen/print summary;
do not merely say "C2 diagram". Check the rendered result at its expected
documentation size and, when colour carries any reinforcement, in grayscale
or a colour-vision simulation. Ask affected reviewers for feedback when the
view is used outside the development team.

### Tell the architecture story from context to detail

Place architecture views in narrative order: state the requirement, outcome,
or decision first; introduce C1 context before C2 containers; introduce the
relevant C2 container before its C3 components; and give C4 mappings or code
rules only after the reader knows why that boundary matters. Link directly to
the next level rather than expecting a reader to find it. Omit levels that do
not answer the audience's question, but never open a review with a class or
module view that has no stated system context.

For left-to-right readers, make the primary interaction read left to right
and top to bottom. In structural views, place people or calling systems near
the start, services/processes in the middle, and data stores or infrastructure
where the layout makes their supporting role clear (often below). For a
hexagonal view, make the centre or an explicit start marker the entry point
and order adapters consistently around it. Render and narrate the diagram to
check that the explanation does not jump unpredictably around the canvas.

Draw one directed relationship for one meaning and label it as a verb phrase
in that direction. Do not collapse a request and response into a two-headed
arrow: show both where both meanings matter, normally in a runtime sequence.
Use a double-ended relation only when exactly the same relationship is true in
both directions, which is rare. Distinguish request, response, event, data
replication, and ownership with a label and, when styles differ, the legend.

### Choose notation deliberately

Use C4-PlantUML for this project's architecture structure: C1 for context,
C2 for deployable containers, C3 for generated application-module components,
and code mappings plus executable tests for C4 code. Do not replace a clear
C4 view with UML simply because the source is Java, and do not put provider
or technology icons in place of C4 names and responsibility labels. An icon
may reinforce a familiar technology only when removing it leaves the diagram
fully understandable; label its service and version/type where that matters.

Use sequence, process, or Gherkin-linked runtime views for behaviour over
time; keep them separate from a C4 structural view. A diagram has one reason
to change: structure, runtime interaction, deployment topology, domain model,
or a decision comparison. Split a hybrid diagram instead of explaining mixed
semantics with increasingly elaborate symbols.

Follow the normal meaning of the chosen notation. If the audience needs a
simplified or adapted convention, state the variation beside the view and add
the smallest useful legend; do not silently overload a C4 boundary, arrow, or
stereotype. Avoid culture-specific or ambiguous symbols for status, action,
or risk. Consistent labels, shapes, colours, and fonts across views reduce
the cost of learning the documentation.

### Compose an honest, legible architecture view

Render for the medium readers will use. Source-controlled diagrams in the
documentation normally need a landscape, screen-readable composition rather
than a portrait page: the whole view must be legible without excessive zoom
or scrolling. If a necessary view is too large, supply an overview followed
by scoped child views or crops that repeat the title, boundary, and essential
legend. Do not solve an oversized diagram by shrinking its text.

Use the repository's clean C4-PlantUML style consistently. A sketch-like
style is only for an explicitly marked exploratory workshop artefact; an ADR,
design record, or implementation review needs stable, professional source
that can be regenerated. Style supports the diagram's maturity and purpose;
it never substitutes for evidence or a decision.

Do not imply capacity, replication, ordering, priority, ownership, or
causality merely by box size, proximity, or placement. Keep like logical
elements the same visual weight unless relative scale is intentional, labelled
with its measure and range, and supported by the design. A deployment view
states actual replica semantics (for example, fixed count, minimum/maximum,
or one-per-site) instead of an ambiguous `xN`. Keep comparisons on a common
scale, or state the different scale prominently.

Arrange groups with deliberate whitespace and approximate balance around the
main flow. Align related elements and repeat sizes/styles for comparable
elements; use asymmetry only to direct attention to the explicitly labelled
focus. Inspect the rendered whole before publication: a technically accurate
view that looks unbalanced, clipped, or crowded still fails its audience.

### Write the accompanying architecture text for its reader

Use plain, direct English in titles, labels, legends, captions, ADR links,
and adjacent architecture text. Prefer short sentences, concrete nouns, and
active verbs such as "Gateway sends", "Authorizer verifies", or "DBA grants".
Avoid idioms, sarcasm, decorative jargon, and long chains of subordinate
clauses. A relationship label explains what happens; it does not copy a Java
method name or a vague word such as "handles".

Use the glossary and ADR-23 terms consistently. Define an acronym at its
first use in a view or nearby text unless its target audience demonstrably
uses it every day; put recurring abbreviations in the glossary or legend.
Never alternate near-synonyms such as service, application, component, and
container when they name distinct C4 concepts.

Structure a view's text as a small pyramid: lead with the conclusion,
decision, or reader action; then state scope, intended audience, and key
supporting facts; then link to detailed evidence. State material non-scope
and prerequisite reading when a reader could reasonably expect them. A
technical reviewer should be able to stop after the first paragraph and know
why the view exists and what response it asks for.

### Use a diagram review as a two-way technical conversation

Open a review with a short factual headline: the proposed decision or outcome,
the evidence behind it, and the response needed. Show the C1/C2 context before
detail, then ask open questions about assumptions, failure modes, operational
impact, and alternatives. Listen for objections rather than treating silence
as approval; restate the concern and the agreed next step in plain language.

Invite people with affected roles—not only people likely to agree—to review a
structural decision. Record material consultation, disagreement, uncertainty,
and rejected alternatives in the ADR or linked design text. Separate observed
facts, measurements, and requirements from inference or preference. This
slows confirmation bias and groupthink without making an architecture diagram
perform a social or persuasive role it cannot support.

Adapt a live or asynchronous review to the audience: give context before
acronyms, leave time for questions, offer a text path as well as the rendered
view, and do not infer agreement from a person's communication style, camera,
or silence. The repository records the resulting decision and evidence, not
body-language interpretations or attempts to pressure agreement.

### Make an architectural argument trustworthy

Use the diagram to make a falsifiable case, not to create confidence by style.
For each important structural claim, link the requirement or quality attribute,
the ADR or constraint, and the narrowest available evidence: an experiment,
integration test, architecture test, operational measurement, or authoritative
external source. Cite the source beside the claim or in linked text so a
reader can inspect it; name the version, date, conditions, and limits of a
measurement where those affect the conclusion.

Be transparent about assumptions, uncertainty, residual risk, and a relevant
conflict of interest. A scenario may make impact vivid—for example, the
failure a boundary prevents—but it must be labelled as an example, not
evidence that it always happens. Do not exaggerate outcomes, invent certainty,
or use emotional language to conceal a trade-off.

When a view supports a choice, point to an ADR that states decision drivers,
options, evaluation criteria, decision, consequences, and material
consultation. Surface credible counterarguments and say why the chosen option
is preferred under the stated criteria. This gives readers the logical chain
from context through evidence to decision, while leaving room to challenge it.

For an ADR or constraint that changes structure, add it to the C4 evidence
map. Give the decision an OpenFastTrace ID, `Covers:` its constraint,
requirement, threat, or the broader ADR it refines (the covered item adds
`dsn` to its `Needs`, ADR-166), and—once implemented—`Needs: utest` (and `impl` only if a production
method carries the decision, never as a placeholder). Put `[utest -> dsn~...~N]` beside the
narrowest test that proves a code-checkable rule.

Use ArchUnit or Spring Modulith only for a fact that can be decided from
compiled code: package/module dependencies, annotations, type placement,
layer direction, or a prohibited technology dependency. Use the
`enforce-architecture-rules` skill and state the ADR in `because(...)`.
Do not encode diagram review as brittle package assertions: responsibility
descriptions, diagram scope, external contracts, deployment ownership,
operational boundaries, and rationale need human C4 review. Keep those facts
clear in the diagram, relationship labels, and its legend.

### arc42 companions

C4 is the structural drill-down inside the repository's arc42 design record,
not a replacement for it. Read `doc/design/c4/README.md` before a structural
change and update the linked arc42 companion in the same change when it is
affected: context and scope for C1 actors and systems; building-block view
for C2/C3/C4 responsibilities; runtime view for changed behavior over time;
deployment view for topology, networks, replicas, or volumes; quality
requirements and risks for a changed quality attribute or exposure. Keep
requirements, rationale, runtime sequences, deployment detail, and risks in
those chapters rather than duplicating them in a C4 diagram or ArchUnit test.

The C4 evidence map records the corresponding OpenFastTrace `dsn~…` IDs.
Keep that map, its decision record, and its listed arc42 companions together:
the focused `C4ArchitectureDocumentationTest` and root OpenFastTrace trace
are pre-commit checks for those files, so stage their synchronized change as
one commit.

## Recorded exceptions

The root package keeps the shared database infrastructure (`ConfigurationDatabaseSettings`,
the plugin's `SqlDialect` and connection support, ...), which adapters use and the domain and application must not.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.

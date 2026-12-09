# Composition Glossary

The ubiquitous language of the composition bounded context (naming: ADR-23). Actors and shared terms are in the [global glossary](../glossary.md).

| Term | Definition |
|---|---|
| Aggregate | A cluster of domain objects saved and loaded as one unit, through its root, in one transaction; marked `@Aggregate`. |
| Aggregate identity | The field that names one aggregate instance; marked `@AggregateId`. |
| Domain field | A field of an aggregate or an event with its domain type (`@Field`), which becomes a typed column of the state table. |
| Domain type | The SQL-neutral type of a domain field: `TEXT`, `INTEGER`, `DECIMAL(p,s)`, `BOOLEAN`, `TIMESTAMP`, `UUID`, or `JSON`; declared as text (`@Field(type = "DECIMAL(12,2)")`) or inferred from the Java type, and refused when it is unknown or does not fit (`dom~domain-type~1`). |
| Aggregate descriptor | The domain schema's description of one aggregate: its name, its one identity, and its domain fields (`dom~aggregate-descriptor~1`). |
| Event descriptor | The domain schema's description of one domain event: its name, version, the aggregate that records it, its fields, and its channels. |
| Domain event | An immutable fact that an aggregate records, with a name and a version (`@DomainEvent`). |
| Channel | A named destination of events (`@DomainEvent(channels = ...)`), from which channel consumers receive them in order. |
| Domain schema | The JSON description of every aggregate, field, event, version, channel, and upcast of an application, written by the composer, versioned, and compared with the previous one. |
| Event envelope | The stored form of one event: stream, version, event type and version, JSON payload, metadata (causation, correlation, idempotency key), and the time it was recorded. |
| Stream | The ordered events of one aggregate instance. |
| Expected version | The version of the stream a save is based on; a save whose expected version is not the stream's current version is refused (optimistic concurrency). |
| Idempotency key | A key of the client that makes a repeated save store nothing new and give the same answer. |
| Event table | The append-only, time-series table of an aggregate's events (`<aggregate>_event`), the only source of truth, partitioned by the time each event is recorded (ADR-70). |
| Stream table | The table with one row per stream and its current version (`<aggregate>_stream`), which keeps two saves of the same version from both committing (ADR-70). |
| Idempotency table | The table of the idempotency keys of saves already made (`<aggregate>_idempotency`). |
| Database plugin | The module that implements the database SPI for one database, such as `ddc-database-postgresql`, found by its name (`-Addc.database`) on the annotation processor path (ADR-56). |
| Generated migration | The migration the composer writes per aggregate into `db/migration/ddc/` (`V1_<n>__ddc_<aggregate>.sql`), creating its tables in the dialect of the database plugin. |
| State table | The table of an aggregate's current state, one typed column per domain field, written in the same transaction as its events, with the validity period of every state for queries as of a time. |
| Outbox | The table of events waiting for their channels, written in the same transaction as the events. |
| Upcast | A declared transformation of an older event or command version into the current one, so older clients keep working. |
| Replay | Rebuilding the state of aggregates by applying their events in order, from the start, from a position, or up to a time; the stored state must always equal a replay. |
| Hash key | The deterministic hash of an aggregate's type and business key, used as its stream identity and in link tables, the same in every database. |
| Hashdiff | The hash of a state row's attributes, stored with it, which shows a change of the row in one comparison. |
| Record source | The client, login role, and path (repository or message) an event came by. |
| Link table | An append-only table of references between aggregates, keyed by their hash keys and the role of the reference, with the period in which each link is in effect when it can end. |
| Point-in-time table | A derived, rebuildable table with the state of every aggregate of a type at each declared point in time. |
| Raw and derived | Events are the raw layer, never changed; state, links' current view, point-in-time tables, and projections are derived and rebuildable from them. |
| Process manager | A class that coordinates several aggregates by reacting to their events and sending commands; each instance is event-sourced and found by its association property. |
| Compensatable step | A process step whose effect a compensation can undo while the process has not passed its pivot step (ADR-175). |
| Compensation | The step that undoes a compensatable step's effect: an inverse command, a reversing event, or a compensating transaction with an outside system; it runs once, in reverse order of the completed steps. |
| Pivot step | The point of no return of a business process; after it, the process only goes forward, and a failure is recovered forward or becomes a dead letter. |
| Retryable step | A step after the pivot that is retried by its retry policy until it succeeds or becomes a dead letter. |
| Cancelling error | A business failure a process definition names, such as a declined payment; before the pivot it starts the process's cancellation. |
| Process cancellation | The recorded way back of a business process: `ProcessCancelling`, the compensations of its completed compensatable steps in reverse order, and `ProcessCancelled`. |
| Association property | The event field whose value selects the process-manager instance that handles the event. |
| Replay-safe | A handler whose effect stays in derived data and can be repeated; a handler with an outside effect is marked to skip on replay. |
| Consumer group | A named set of event handlers that receives every event once, split into segments that the application's nodes claim. |
| Segment | A share of the streams of a consumer group, chosen by hash key, claimed by one node at a time. |
| Visibility horizon | The oldest transaction still running; a processor reads no event past it, so it never skips an event that commits late. |
| Current table | The generated table with one row per aggregate root or entity, holding its state after the last event; derived, for fast point reads. |
| History table | The generated table that holds every state of a root or entity with its validity period (`<aggregate>_state`); derived. |
| Typed event view | A generated view per event type with one column per payload field, over the event table. |
| Snapshot | A stored state of an aggregate at a version, derived and rebuildable, from which a load or a replay can start. |
| Actor | The one live instance of an aggregate or process manager, on the node that owns its segment, handling its messages one at a time. |
| Mailbox | The bounded queue of an actor's commands and messages. |
| Passivation | Unloading an idle actor from memory; it is recovered from its snapshot and events when needed. |
| Deadline | A durable timer of an aggregate or process manager, recorded as an event, that calls its deadline handler once when due. |
| Retry policy | The attempts, backoff, and retryable errors of a consumer group; an event whose error is not retryable, or that fails its last attempt, goes to its dead-letter channel. |
| Dead-letter channel | The named place of a consumer group where events wait that its handler could not handle, each an event-sourced dead letter. |
| Decision | A recorded, idempotent command on a dead letter: retry, skip with a reason, or route to another handler; it may be made again. |
| Processed mark | The row that records an event as handled by a handler, written in the handler's own transaction. |
| Idempotency key | The key that makes a repeated save, message, or outside effect happen once. |
| Event-sourced actor | An actor that is not an aggregate, written with `@EventSourcedActor`, whose state is event-sourced like an aggregate's. |
| Epoch | The number of an assignment of segments; a node with an older epoch is fenced. |
| Dead letter | An event or delivery that cannot be applied and waits for a person; an event-sourced aggregate that is parked, retried, or discarded. |
| Correction | An event that replaces the effect of an earlier wrong event; the state is rebuilt by rewinding to the wrong event and replaying every later event. |
| Domain repository | The generated class that saves and loads one aggregate type with SQL of the dialect, and runs the raw SQL of its declared query methods. |
| Command | A request to change an aggregate, a record with its target aggregate identity (`@TargetAggregateId`), handled by a command handler of the aggregate (`@CommandHandler`). |
| Event-sourcing handler | A method of the aggregate that changes its state from one event (`@EventSourcingHandler`); the only place the state changes, both when handling a command and when replaying. |
| Aggregate base | The generated abstract class of an aggregate, with its identity, handlers, and annotations; the developer's subclass holds the business logic and is never overwritten. |
| Event processor | A component of the client application whose event handlers (`@EventHandler`) receive events in global order from a kept position, and can be reset (`@ResetHandler`) and replayed. |
| SQL dialect | The part of a database plugin that writes the DDL and DML of the generated tables and repositories for its database. |

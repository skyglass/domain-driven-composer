# Composition Domain Model

Module: sgc-composer. Composition turns the annotated domain model of an application into persistence: at build time, the composer reads the aggregates, their identity, fields and types, commands, events, and the channels of each event, writes the JSON domain schema, generates a domain repository per aggregate that saves and loads it as events and state with plain SQL, and generates the DDL of its tables, all in the dialect of the chosen database plugin. The developer writes no SQL; every client can still read everything with SQL.

Status: the domain schema compiler and the aggregate table generator are implemented (`describe-aggregates-with-annotations-and-compile-a-domain-schema`, `generate-the-event-state-and-outbox-tables-in-the-dialect-of-a-plugin`); everything else is specified, not implemented. The building blocks follow ADR-20 (hexagonal layers) and ADR-42 (jMolecules); use cases coordinate and the rules live in the domain model (ADR-19).

## Building Blocks

See the [glossary](glossary.md) for every term and the [entity model](entity_model_relationship.md) for their relationships.

## Code Mapping

`DomainModelSynchronizationArchitectureTest` compares this table with the code (ADR-18). `PLANNED` rows have no type yet; the issue that adds a type changes its row to `IMPLEMENTED`.

| Model element | Java type | Status | Attributes outside the type |
|---------------|-----------|--------|-----------------------------|
| DomainSchema | `net.skycomposer.sgc.composer.domain.DomainSchema` | IMPLEMENTED | upcasts, version |
| AggregateDescriptor | `net.skycomposer.sgc.composer.domain.AggregateDescriptor` | IMPLEMENTED | - |
| EventDescriptor | `net.skycomposer.sgc.composer.domain.EventDescriptor` | IMPLEMENTED | - |
| FieldDescriptor | `net.skycomposer.sgc.composer.domain.FieldDescriptor` | IMPLEMENTED | - |
| DomainType | `net.skycomposer.sgc.composer.domain.DomainType` | IMPLEMENTED | - |
| DomainSchemaCompiler | `net.skycomposer.sgc.composer.application.service.DomainSchemaCompilerUseCase` | IMPLEMENTED | - |
| AggregateTableGenerator | `net.skycomposer.sgc.composer.application.service.AggregateTableGeneratorUseCase` | IMPLEMENTED | - |
| EventEnvelope | `net.skycomposer.sgc.composer.domain.EventEnvelope` | PLANNED | stream, version, type, payload, metadata, recordedAt |
| SchemaCompatibility | `net.skycomposer.sgc.composer.domain.SchemaCompatibility` | PLANNED | previous schema, next schema, findings |
| StateReplay | `net.skycomposer.sgc.composer.domain.StateReplay` | PLANNED | stream, up to position or time, rebuilt state |
| RepositoryGenerator | `net.skycomposer.sgc.composer.application.service.RepositoryGeneratorUseCase` | PLANNED | generate |
| AggregateModelGenerator | `net.skycomposer.sgc.composer.application.service.AggregateModelGeneratorUseCase` | PLANNED | generate from the context's model.md and glossary |
| AggregateLifecycle | `net.skycomposer.sgc.model.AggregateLifecycle` | PLANNED | apply |
| CommandGateway | `net.skycomposer.sgc.client.CommandGateway` | PLANNED | send |
| EventProcessor | `net.skycomposer.sgc.client.EventProcessor` | PLANNED | position, reset, replay |
| SqlDialect | `net.skycomposer.sgc.database.spi.SqlDialect` | IMPLEMENTED | insertEvent, upsertState, insertOutbox, selectStream |

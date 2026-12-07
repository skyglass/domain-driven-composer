# Replication Domain Model

Module: ddc-gateway (`replication`). Replication keeps replicable schemas of the reference database the same on subscriber databases, in commit order, through the replication port of the database plugin, verifies every applied transaction by a checksum chained over the journal, detects direct writes to a subscriber, and promotes the most advanced subscriber when the reference has been down for longer than configured.

Status: specified, not implemented. The building blocks follow ADR-20 (hexagonal layers) and ADR-42 (jMolecules); use cases coordinate and the rules live in the domain model (ADR-19).

## Building Blocks

See the [glossary](glossary.md) for every term and the [entity model](entity_model_relationship.md) for their relationships.

## Code Mapping

`DomainModelSynchronizationArchitectureTest` compares this table with the code (ADR-18). `PLANNED` rows have no type yet; the issue that adds a type changes its row to `IMPLEMENTED`.

| Model element | Java type | Status | Attributes outside the type |
|---------------|-----------|--------|-----------------------------|
| JournalEntry | `io.github.skyglass.ddc.gateway.replication.domain.JournalEntry` | PLANNED | position, transaction rows, commit time, chained checksum |
| TransactionChecksum | `io.github.skyglass.ddc.gateway.replication.domain.TransactionChecksum` | PLANNED | previous checksum, canonical rows, value |
| Subscriber | `io.github.skyglass.ddc.gateway.replication.domain.Subscriber` | PLANNED | database, applied position, state (an event-sourced aggregate) |
| NativeTransactionLogReader | `io.github.skyglass.ddc.database.spi.NativeTransactionLogReader` | PLANNED | open, readCommitted, acknowledge, close |

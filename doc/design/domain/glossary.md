# Glossary

The terms that every bounded context shares. Each context's own terms are in its `glossary.md`; the actors are in
[actors.md](actors.md).

| Term | Definition |
|---|---|
| Event sourcing | Storing every change as an immutable event and deriving the state from the events. |
| Database plugin | The module that implements the database SPI for one database (PostgreSQL for now). |
| Reference database | The database that decides every transaction; the others are its subscribers. |
| Configuration database | The gateway's own PostgreSQL database, holding its event-sourced state. |
| Domain schema | The JSON description of an application's aggregates, events, and channels (composition). |
| Journaled schema | A schema whose transactions are journaled and replicated to subscribers (replication). |
| State checkpoint | The derived state of one aggregate at a recorded event position, from which a load, an as-of read, or a rebuild replays only later events; written by the instance that owns the aggregate's partition (ADR-110). Not an Iceberg table snapshot; older IDs and slugs say "snapshot" and keep their names. |
| Replicable virtual schema | A schema whose PostgreSQL databases, its reference and its subscribers, follow its own transaction log, which only the gateway writes; it may start from a customer's Iceberg namespace and is independent of it afterwards (ADR-154). |
| Transaction log | The ordered, checksummed entries of a replicable schema in object storage, in the proprietary or the Iceberg-compatible format (ADR-156). |

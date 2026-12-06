# Resolved Issues

## Considered and not pursued

* **A buffered transaction log with asynchronous SQL in the gateway.** The product focuses on generated, synchronous
  aggregate transactions; replication reads the committed transactions instead (ADR-62, ADR-80).
* **Virtual and external schemas served by the gateway.** Out of scope; reads are the database's own SQL (ADR-83).
* **An object-relational mapper.** Repositories and DDL are generated at build time from the domain model (ADR-72).
* **Commands sent as messages to the gateway.** Messages carry events with an expected version; commands stay in the
  application's aggregates (`publish-domain-schemas-and-translate-event-sourcing-messages`).
* **Extension syntax such as `AS OF TIMESTAMP` in OS-1.** Plain SQL on validity periods comes first; the syntax is
  OS-3 (`query-state-as-of-a-time-with-extension-syntax`).

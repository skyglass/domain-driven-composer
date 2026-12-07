# Entity Model

The aggregates shared across contexts by reference. Each context's own entity model is in its folder.

```mermaid
erDiagram
    DOMAIN_SCHEMA ||--o{ AGGREGATE_DESCRIPTOR : describes
    AGGREGATE_DESCRIPTOR ||--o{ EVENT_DESCRIPTOR : records
    EVENT_DESCRIPTOR }o--o{ CHANNEL : "delivered to"
    REPLICABLE_SCHEMA ||--|| REFERENCE_DATABASE : "decided by"
    REPLICABLE_SCHEMA ||--o{ SUBSCRIBER : "applied to"
    REPLICABLE_SCHEMA ||--o{ JOURNAL_ENTRY : journals
```

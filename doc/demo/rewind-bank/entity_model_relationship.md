# Rewind Bank Entities

```mermaid
erDiagram
    ACCOUNT ||--o{ TRANSFER : "is from"
    ACCOUNT ||--o{ TRANSFER : "is to"
    ACCOUNT ||--o{ DEAD_LETTER : "may wait for"
    TRANSFER ||--o{ DEAD_LETTER : "may wait for"
```

# Operations Entity Model

```mermaid
erDiagram
    ADMINISTRATORACTION {
        string name
    }
    CONFIGURATIONSETTING {
        string name
    }
    CONFIGURATIONSETTINGREPOSITORY {
        string name
    }
    INSTANCEGROUP {
        string name
    }
    GROUPENTRY {
        string kind
        string idempotencyKey
        bytes metadata
    }
    GROUPSTATUS {
        string peer
        string leader
        long term
    }
    ENTRYAPPLIER {
        string kind
    }
    COMMITTEDENTRY {
        long index
        long term
    }
    PEERROLE {
        string name
    }
    INSTANCEGROUP ||--o{ GROUPENTRY : "orders"
    INSTANCEGROUP ||--|| GROUPSTATUS : "reports"
    INSTANCEGROUP ||--o{ ENTRYAPPLIER : "applies entries with"
    GROUPENTRY ||--o| COMMITTEDENTRY : "becomes"
    GROUPSTATUS ||--|| PEERROLE : "names"
```

The relationships are drawn when the first issue of this context designs them (`reconcile-diagrams`).

# Statement Intake Entity Model

```mermaid
erDiagram
    CLIENTSESSION {
        string name
    }
    STATEMENTFORWARDER {
        string name
    }
    WIREPROTOCOLSERVER {
        string name
    }
    SCHEMACONFIGURATION {
        string schema
        string mode
        string reference
    }
    STATEMENTANALYSIS {
        string kind
        string relations
    }
    STATEMENTROUTERDOMAINSERVICE {
        string name
    }
    ROUTEDECISION {
        string route
        string reference
        string refusal
    }
    CLIENTSESSION ||--o{ STATEMENTANALYSIS : "sends statements analyzed as"
    STATEMENTROUTERDOMAINSERVICE ||--o{ ROUTEDECISION : "decides"
    STATEMENTANALYSIS ||--|| ROUTEDECISION : "is routed by"
    SCHEMACONFIGURATION }o--o{ ROUTEDECISION : "decides the mode of"
```

The session, forwarder, and protocol server are drawn with their relationships by
`pass-postgresql-statements-through-with-the-clients-own-login` (`reconcile-diagrams`).

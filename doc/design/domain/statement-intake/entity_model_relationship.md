# Statement Intake Entity Model

```mermaid
erDiagram
    REFERENCEDATABASE {
        string name
        string host
        int port
        string database
    }
    CLIENTSESSION {
        string reference
        string schema
    }
    WIREPROTOCOLSERVER {
        string name
    }
    STATEMENTFORWARDER {
        string name
    }
    SCHEMACONFIGURATION {
        string schema
        string mode
        string reference
    }
    SCHEMADECLARATION {
        string schema
        string mode
        string reference
        string declaredBy
        timestamp declaredAt
    }
    GATEWAYSTATEMENT {
        string kind
        string schema
    }
    SESSIONFACTS {
        string role
        boolean inTransaction
        boolean administers
    }
    SCHEMADECLARATIONDOMAINSERVICE {
        string name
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
    PROTOCOLSESSIONS {
        int sessionLimit
        int openSessions
        timestamp drainDeadline
    }
    PROTOCOLSESSIONS ||--o{ CLIENTSESSION : "bounds and drains"
    WIREPROTOCOLSERVER ||--o{ CLIENTSESSION : "serves, with the client's own login"
    REFERENCEDATABASE ||--o{ CLIENTSESSION : "is the database of"
    CLIENTSESSION ||--o{ STATEMENTANALYSIS : "sends statements analyzed as"
    STATEMENTFORWARDER ||--o{ ROUTEDECISION : "admits a statement by"
    STATEMENTROUTERDOMAINSERVICE ||--o{ ROUTEDECISION : "decides"
    STATEMENTANALYSIS ||--|| ROUTEDECISION : "is routed by"
    SCHEMACONFIGURATION }o--o{ ROUTEDECISION : "decides the mode of"
    SCHEMACONFIGURATION }o--|| REFERENCEDATABASE : "names"
    CLIENTSESSION ||--o{ GATEWAYSTATEMENT : "sends"
    CLIENTSESSION ||--|| SESSIONFACTS : "tells"
    SCHEMADECLARATIONDOMAINSERVICE ||--o{ SCHEMADECLARATION : "decides, from a gateway statement and session facts"
    SCHEMADECLARATION ||--|| SCHEMACONFIGURATION : "holds"
```

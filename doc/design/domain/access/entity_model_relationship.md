# Access Entity Model

```mermaid
erDiagram
    TOKENLOGIN {
        string subject
        string role
        timestamp expiry
        boolean renewable
    }
    PASSWORDLOGINS {
        string kind
    }
    CLIENTCREDENTIALS {
        string clientId
    }
    GRANTREQUIREMENT {
        string name
    }
    TOKENVALIDATOR {
        string issuer
    }
    TOKENVALIDATOR ||--o{ TOKENLOGIN : "validates"
    CLIENTCREDENTIALS ||--o{ TOKENLOGIN : "issues the token of a client-secret"
    PASSWORDLOGINS ||--o{ TOKENLOGIN : "decides the meaning of the password of"
```

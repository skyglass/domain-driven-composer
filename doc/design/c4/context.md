# C1: System Context

```mermaid
C4Context
    title Domain-Driven Composer: system context
    Person(developer, "Developer", "Specifies and annotates the domain model")
    Person(analyst, "Analyst", "Reads events, state, and history with SQL")
    Person(administrator, "Administrator", "Operates the gateway, decides dead letters")
    System_Ext(app, "Client application", "Built with the composer; sends SQL and messages")
    System_Ext(consumer, "Channel consumer", "Receives the events of its channels")
    System(ddc, "Domain-Driven Composer", "Composer at build time; gateway at run time")
    SystemDb_Ext(reference, "Reference database", "Holds the events and state of the applications")
    SystemDb_Ext(subscribers, "Subscriber databases", "Replicas with chained checksums")
    SystemDb_Ext(configuration, "Configuration database", "The gateway's own state as events")
    System_Ext(idp, "OpenID provider", "Keycloak: tokens and their validation")
    Rel(developer, ddc, "Builds with")
    Rel(app, ddc, "Database protocol")
    Rel(analyst, ddc, "Database protocol")
    Rel(administrator, ddc, "Admin REST API")
    Rel(ddc, reference, "Forwards sessions")
    Rel(ddc, subscribers, "Applies the journal")
    Rel(ddc, configuration, "Stores its events")
    Rel(ddc, idp, "Validates tokens")
    Rel(consumer, reference, "Reads its channels")
```

The prose of this view is [Context and Scope](../context_and_scope.md).

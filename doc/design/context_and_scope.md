# Context and Scope

```mermaid
flowchart LR
    dev["Developer"] -- "specification, annotations" --> build["Application build<br/>(ddc-composer)"]
    build -- "generated repositories, DDL" --> app["Client application"]
    app -- "database protocol: SQL, messages" --> gw["Gateway (ddc-gateway)"]
    analyst["Analyst, SQL tools"] -- "database protocol: SQL" --> gw
    admin["Administrator"] -- "admin REST API" --> gw
    gw -- "forwarded sessions" --> ref[("Reference database")]
    gw -- "apply journal" --> sub[("Subscriber databases")]
    gw -- "own state as events" --> cfg[("Configuration database")]
    gw -- "token validation" --> idp["OpenID provider (Keycloak)"]
    consumer["Channel consumer"] -- "LISTEN, read outbox" --> ref
```

Outside the product's responsibility:

* the databases themselves, and their roles and grants, which belong to the DBA;
* the identity provider;
* the business logic of an application, which lives in its aggregate subclasses.

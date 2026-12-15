# C2: Containers

```mermaid
C4Container
    title SQL Gateway Composer: modules
    Person(developer, "Developer")
    System_Boundary(build, "Build time") {
        Container(composer, "sgc-composer", "Annotation processor", "Model, domain schema, repositories, DDL")
        Container(model, "sgc-model", "Library", "Annotations, actors, domain schema")
    }
    System_Boundary(run, "Run time") {
        Container(gateway, "sgc-gateway", "Spring Boot on Jetty", "intake, access, operations, replication; WebSocket protocol, REST API, wire protocol")
        Container(client, "sgc-client", "Library", "CommandGateway, actor host, consumer groups")
        Container(jdbc, "sgc-jdbc", "JDBC driver", "Thin driver over the gateway protocol: failover, Keycloak login, messages")
        Container(cloudbeaver, "sgc-cloudbeaver", "CloudBeaver plugin", "Adds sgc-jdbc to CloudBeaver Community Edition, and its image")
        Container(demo, "sgc-demo", "Spring Boot", "Rewind Bank")
    }
    System_Boundary(plugins, "Plugins and support") {
        Container(errors, "sgc-errors", "Library", "Error codes with mitigations")
        Container(dbspi, "sgc-database-spi", "Library", "Database provider SPI")
        Container(postgresql, "sgc-database-postgresql", "Provider", "PostgreSQL, the first database provider")
        Container(idspi, "sgc-identity-spi", "Library", "Token validation ports")
        Container(keycloak, "sgc-identity-keycloak", "Plugin", "Keycloak")
        Container(objectstorage, "sgc-object-storage", "Library", "Object storage port: a directory, SeaweedFS, Amazon S3")
        Container(testsupport, "sgc-test-support", "Test library", "Shared test database, fixtures")
        Container(coverage, "sgc-coverage", "Build report", "Combined test coverage of every product module, never shipped")
    }
    Rel(developer, composer, "Builds with")
    Rel(demo, client, "Uses")
    Rel(demo, jdbc, "Connects through")
    Rel(client, model, "Uses")
    Rel(composer, model, "Reads")
    Rel(composer, dbspi, "Generates through")
    Rel(gateway, client, "Hosts its own actors with")
    Rel(gateway, dbspi, "Uses")
    Rel(gateway, idspi, "Uses")
    Rel(postgresql, dbspi, "Implements")
    Rel(keycloak, idspi, "Implements")
    Rel(jdbc, gateway, "Gateway protocol over WebSocket")
    Rel(cloudbeaver, jdbc, "Loads")
    Rel(dbspi, errors, "Uses")
```

The responsibilities of each module are in the [Building Block View](../building_block_view.md).

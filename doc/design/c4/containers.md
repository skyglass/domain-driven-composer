# C2: Containers

```mermaid
C4Container
    title Domain-Driven Composer: modules
    Person(developer, "Developer")
    System_Boundary(build, "Build time") {
        Container(composer, "ddc-composer", "Annotation processor", "Model, domain schema, repositories, DDL")
        Container(model, "ddc-model", "Library", "Annotations, actors, domain schema")
    }
    System_Boundary(run, "Run time") {
        Container(gateway, "ddc-gateway", "Spring Boot on Jetty", "intake, access, operations, replication; WebSocket protocol, REST API, wire protocol")
        Container(client, "ddc-client", "Library", "CommandGateway, actor host, consumer groups")
        Container(jdbc, "ddc-jdbc", "JDBC driver", "Thin driver over the gateway protocol: failover, Keycloak login, messages")
        Container(cloudbeaver, "ddc-cloudbeaver", "CloudBeaver plugin", "Adds ddc-jdbc to CloudBeaver Community Edition, and its image")
        Container(demo, "ddc-demo", "Spring Boot", "Rewind Bank")
    }
    System_Boundary(plugins, "Plugins and support") {
        Container(errors, "ddc-errors", "Library", "Error codes with mitigations")
        Container(dbspi, "ddc-database-spi", "Library", "Database provider SPI")
        Container(postgresql, "ddc-database-postgresql", "Provider", "PostgreSQL, the first database provider")
        Container(idspi, "ddc-identity-spi", "Library", "Token validation ports")
        Container(keycloak, "ddc-identity-keycloak", "Plugin", "Keycloak")
        Container(objectstorage, "ddc-object-storage", "Library", "Object storage port: a directory, SeaweedFS, Amazon S3")
        Container(testsupport, "ddc-test-support", "Test library", "Shared test database, fixtures")
        Container(coverage, "ddc-coverage", "Build report", "Combined test coverage of every product module, never shipped")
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

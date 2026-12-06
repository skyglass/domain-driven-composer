# Building Block View

| Module | Responsibility | Depends on |
|---|---|---|
| `ddc-errors` | error codes with mitigations | |
| `ddc-database-spi` | `SqlDialect`, `WireProtocolServer`, `LoginForwarder`, `GrantInspector`, `ReplicationPort`, `ChannelNotifier` | `ddc-errors` |
| `ddc-database-postgresql` | the PostgreSQL plugin | `ddc-database-spi` |
| `ddc-identity-spi`, `ddc-identity-keycloak` | token validation, subject mapping | `ddc-errors` |
| `ddc-model` | annotations, `AggregateLifecycle`, domain schema, event envelope, REST model | |
| `ddc-composer` | annotation processor: model from specification, domain schema, repositories, DDL | `ddc-model`, `ddc-database-spi` |
| `ddc-jdbc` | JDBC driver `jdbc:ddc://`: failover, token login, messages; delegates to the plugin's driver (ADR-107) | `ddc-database-spi` |
| `ddc-client` | `CommandGateway`, `EventProcessor`, `ChannelConsumer`, admin client | `ddc-model` |
| `ddc-gateway` | `intake`, `access`, `operations`, `replication` (Spring Modulith) | SPIs, plugins at runtime, composer at build time |
| `ddc-test-support` | the shared PostgreSQL container | |
| `ddc-demo` | Rewind Bank, on a configured number of nodes | `ddc-client`, `ddc-jdbc`, `ddc-composer` |

`DatabaseNeutralityArchitectureTest` keeps every database-specific dependency inside a plugin (ADR-56).

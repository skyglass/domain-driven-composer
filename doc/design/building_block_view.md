# Building Block View

| Module | Responsibility | Depends on |
|---|---|---|
| `ddc-errors` | error codes with mitigations | |
| `ddc-database-spi` | `DatabaseProvider` (ADR-151), with the optional ports `SqlDialect`, `WireProtocolServer`, `LoginForwarder`, `GrantInspector`, `NativeTransactionLogReader` (required of a reference database), `ChannelNotifier` | `ddc-errors` |
| `ddc-database-postgresql` | the PostgreSQL provider, the first of the pluggable database providers | `ddc-database-spi` |
| `ddc-database-postgresql-transaction-logs` (planned, created by `commit-writes-to-the-transaction-log-and-apply-them-to-postgresql`) | the PostgreSQL adapters of both transaction log formats, part of the PostgreSQL provider's distribution (ADR-156) | `ddc-database-spi` |
| `ddc-identity-spi`, `ddc-identity-keycloak` | token validation, subject mapping | `ddc-errors` |
| `ddc-object-storage` | `ObjectStorage`, one port to keep objects in S3-compatible storage with a conditional create: a directory for tests, and S3 for SeaweedFS and Amazon S3 (ADR-155) | `ddc-errors` |
| `ddc-model` | annotations, `AggregateLifecycle`, domain schema, event envelope, REST model | |
| `ddc-composer` | annotation processor: model from specification, domain schema, repositories, DDL | `ddc-model`, `ddc-database-spi` |
| `ddc-jdbc` | JDBC driver `jdbc:ddc://`: a thin driver over the gateway's WebSocket protocol, failover, Keycloak login, messages (ADR-153) | `ddc-errors` |
| `ddc-cloudbeaver` | A CloudBeaver Community Edition plugin that declares and enables `ddc-jdbc`, and a Dockerfile of CloudBeaver with it (ADR-199) | none; the image takes `ddc-jdbc`'s self-contained jar |
| `ddc-client` | `CommandGateway`, `EventProcessor`, `ChannelConsumer`, admin client | `ddc-model` |
| `ddc-gateway` | `intake`, `access`, `operations`, `replication` (Spring Modulith) | SPIs, plugins at runtime, composer at build time |
| `ddc-test-support` | the shared PostgreSQL container | |
| `ddc-demo` | Rewind Bank, on a configured number of nodes | `ddc-client`, `ddc-jdbc`, `ddc-composer` |
| `ddc-coverage` | the combined coverage reports of every product module, built, never shipped | every product module |

`DatabaseNeutralityArchitectureTest` keeps every database-specific dependency inside a plugin (ADR-56).

# Statement Intake Domain Model

Module: ddc-gateway (`intake`). Statement Intake serves the wire protocol of the reference database (the PostgreSQL protocol v3 for now, through the database plugin), opens each session with the client's own login, passes every SQL statement through unchanged, so that clients use their usual drivers and tools and change only the host, and translates event-sourcing messages into the same SQL the generated repositories run.

Status: specified; the routing by schema configuration and the PostgreSQL pass-through with the client's own login are implemented. The building blocks follow ADR-20 (hexagonal layers) and ADR-42 (jMolecules); use cases coordinate and the rules live in the domain model (ADR-19).

## Building Blocks

See the [glossary](glossary.md) for every term and the [entity model](entity_model_relationship.md) for their relationships.

**Write mode marker** (value object, `dom~write-mode-marker~1`): the leading `ddc:` comment of a statement that
chooses its transaction's write mode, `SYNCHRONOUS` or `ASYNCHRONOUS`, and may carry its idempotency key; the router
takes the write mode with the schemas' configurations (maintainer, 2026-12-14: the marker lives with the router, and
the write intake reads the key from what intake passes on).

## Code Mapping

`DomainModelSynchronizationArchitectureTest` compares this table with the code (ADR-18). `PLANNED` rows have no type yet; the issue that adds a type changes its row to `IMPLEMENTED`.

| Model element | Java type | Status | Attributes outside the type |
|---------------|-----------|--------|-----------------------------|
| ClientSession | `io.github.skyglass.ddc.gateway.intake.domain.ClientSession` | IMPLEMENTED | client login and connection, held by the plugin's relay |
| ReferenceDatabase | `io.github.skyglass.ddc.gateway.intake.domain.ReferenceDatabase` | IMPLEMENTED | certificate |
| DatabaseProviderCatalog | `io.github.skyglass.ddc.gateway.intake.domain.DatabaseProviderCatalog` | IMPLEMENTED | decided at startup |
| ProviderDiscovery | `io.github.skyglass.ddc.gateway.intake.domain.ProviderDiscovery` | IMPLEMENTED | Found, Broken |
| DatabaseProviderFinder | `io.github.skyglass.ddc.gateway.intake.application.service.DatabaseProviderFinderUseCase` | IMPLEMENTED | find at startup, providers |
| DatabaseProvider | `io.github.skyglass.ddc.database.spi.DatabaseProvider` | IMPLEMENTED | name, capabilities, open, optional parts |
| ProviderSession | `io.github.skyglass.ddc.database.spi.ProviderSession` | IMPLEMENTED | execute, batch, prepare, metadata, transactions, cancel |
| LoginCredentials | `io.github.skyglass.ddc.database.spi.LoginCredentials` | IMPLEMENTED | Password, Token |
| ClientSessionOpener | `io.github.skyglass.ddc.gateway.intake.application.service.ClientSessionOpenerUseCase` | IMPLEMENTED | open, references |
| StatementForwarder | `io.github.skyglass.ddc.gateway.intake.application.service.StatementForwarderUseCase` | IMPLEMENTED | admit |
| WireProtocolServer | `io.github.skyglass.ddc.database.spi.WireProtocolServer` | IMPLEMENTED | name, application protocols, open, serve, logins |
| ConnectionOpening | `io.github.skyglass.ddc.database.spi.ConnectionOpening` | IMPLEMENTED | step, consumed, answer |
| ProtocolSession | `io.github.skyglass.ddc.database.spi.ProtocolSession` | IMPLEMENTED | reference TLS, threads, login timeout, open, references, refusal, admit token login |
| LoginForwarder | `io.github.skyglass.ddc.database.spi.LoginForwarder` | IMPLEMENTED | forward |
| ReferenceEndpoint | `io.github.skyglass.ddc.database.spi.ReferenceEndpoint` | IMPLEMENTED | name, host, port, database |
| MessageTranslator | `io.github.skyglass.ddc.gateway.intake.application.service.MessageTranslatorUseCase` | PLANNED | translate, store |
| ConnectionPool | `io.github.skyglass.ddc.gateway.intake.domain.ConnectionPool` | PLANNED | login identity, bound, idle connections |
| StatementRoute | `io.github.skyglass.ddc.gateway.intake.domain.StatementRoute` | PLANNED | statement class, session's last write position, target database |
| PublishedDomainSchema | `io.github.skyglass.ddc.gateway.intake.domain.PublishedDomainSchema` | PLANNED | schema, version (an event-sourced aggregate) |
| StatementRouterDomainService | `io.github.skyglass.ddc.gateway.intake.domain.StatementRouterDomainService` | IMPLEMENTED | route |
| SchemaConfiguration | `io.github.skyglass.ddc.gateway.intake.domain.SchemaConfiguration` | IMPLEMENTED | schema, mode, reference |
| SchemaDeclaration | `io.github.skyglass.ddc.gateway.intake.domain.SchemaDeclaration` | IMPLEMENTED | configuration, declared by, declared at |
| GatewayStatement | `io.github.skyglass.ddc.gateway.intake.domain.GatewayStatement` | IMPLEMENTED | create, drop, show |
| SessionFacts | `io.github.skyglass.ddc.gateway.intake.domain.SessionFacts` | IMPLEMENTED | role, in transaction, administers |
| SchemaDeclarationDomainService | `io.github.skyglass.ddc.gateway.intake.domain.SchemaDeclarationDomainService` | IMPLEMENTED | decide |
| SchemaDeclarer | `io.github.skyglass.ddc.gateway.intake.application.service.SchemaDeclarerUseCase` | IMPLEMENTED | declare, end |
| SchemaLister | `io.github.skyglass.ddc.gateway.intake.application.service.SchemaListerUseCase` | IMPLEMENTED | list |
| GatewayAnswer | `io.github.skyglass.ddc.database.spi.GatewayAnswer` | IMPLEMENTED | completed, rows, refused |
| ClientSessionAccess | `io.github.skyglass.ddc.database.spi.ClientSessionAccess` | IMPLEMENTED | facts, create schema |
| SchemaMode | `io.github.skyglass.ddc.gateway.intake.domain.SchemaMode` | IMPLEMENTED | PASS_THROUGH, BUFFERED, REPLICABLE |
| ProtocolSessions | `io.github.skyglass.ddc.gateway.intake.domain.ProtocolSessions` | IMPLEMENTED | open sessions and drain start, held by the keeper |
| ProtocolSessionKeeper | `io.github.skyglass.ddc.gateway.intake.application.service.ProtocolSessionKeeperUseCase` | IMPLEMENTED | lease, drain, end due, resume |
| NeutralProtocolAdmission | `io.github.skyglass.ddc.gateway.intake.domain.NeutralProtocolAdmission` | IMPLEMENTED | allowed origins and served protocol versions |
| NeutralProtocolSessionServer | `io.github.skyglass.ddc.gateway.intake.application.service.NeutralProtocolSessionServerUseCase` | IMPLEMENTED | log in, then the session's commands on the provider |
| JdbcDriver | `io.github.skyglass.ddc.jdbc.DdcDriver` | IMPLEMENTED | connect by URL; the connection, statements, results, and metadata over the neutral protocol, on the client |
| SessionLease | `io.github.skyglass.ddc.database.spi.SessionLease` | IMPLEMENTED | refusal, end, in transaction, close |
| Route | `io.github.skyglass.ddc.gateway.intake.domain.Route` | IMPLEMENTED | PASS_THROUGH, BUFFER, REPLICATE, REFUSE |
| WriteMode | `io.github.skyglass.ddc.gateway.intake.domain.WriteMode` | IMPLEMENTED | SYNCHRONOUS, ASYNCHRONOUS |
| WriteModeMarker | `io.github.skyglass.ddc.gateway.intake.domain.WriteModeMarker` | IMPLEMENTED | mode, idempotency key |
| RouteDecision | `io.github.skyglass.ddc.gateway.intake.domain.RouteDecision` | IMPLEMENTED | route, reference, refusal |
| StatementRouteResolver | `io.github.skyglass.ddc.gateway.intake.application.service.StatementRouteResolverUseCase` | IMPLEMENTED | resolve |
| StatementAnalyzer | `io.github.skyglass.ddc.database.spi.StatementAnalyzer` | IMPLEMENTED | name, analyze |
| StatementAnalysis | `io.github.skyglass.ddc.database.spi.StatementAnalysis` | IMPLEMENTED | kind, relations |

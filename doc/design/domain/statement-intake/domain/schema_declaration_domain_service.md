# Schema Declaration Domain Service

`dom~schema-declaration-domain-service~1`

The Schema Declaration decides what a removed declaration statement gets, and what a client sees when it lists the
declarations and registrations (ADR-173). A schema needs no declaration, so `CREATE GATEWAY SCHEMA` and `DROP GATEWAY
SCHEMA` are refused, inside a transaction or not, with SQLSTATE `0A000` and an error code whose mitigation says that
the DBA creates the schema and the gateway passes it through. A listing shows only the session's reference, only the
schemas the session's role may use (as the database decides in the client's own session), and no pass-through row an
older release left; it names who declared a schema only to that role. A listing inside a transaction is refused, since
the database's answer about the role's privileges must not depend on the transaction's state. Its rules are the
scenarios of [schema_declaration_domain_service.feature](schema_declaration_domain_service.feature), run by
`SchemaDeclarationDomainServiceDomainAcceptanceTest`.

Needs: scn

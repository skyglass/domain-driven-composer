# Statement Router Domain Service

`dom~statement-router-domain-service~1`

The Statement Router decides the route of one analyzed statement from the configurations of the schemas it names
(ADR-177): a read, and a write on pass-through schemas, pass through to their reference database; a write, a DDL
statement, or a statement outside the grammar on a buffered or replicable schema takes the route of that mode, which is
refused until its issue adds the path; a session statement (transaction control, `SET`, `SHOW`) goes to the session
schema's reference. A name without a schema belongs to the session's schema, and a schema without a configuration is
pass-through on the default reference; in a client session, on the session's reference, and a statement on another
reference than the session's is refused, since the session reaches only its own. Its rules are the scenarios of
[statement_router_domain_service.feature](statement_router_domain_service.feature), run by
`StatementRouterDomainServiceDomainAcceptanceTest`.

Needs: scn

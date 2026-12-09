# Schema Declaration Domain Service

`dom~schema-declaration-domain-service~1`

The Schema Declaration decides what a gateway statement that declares a schema, or ends its declaration, does (ADR-173),
from the statement and the facts of the client's own session: whether it runs inside a transaction, which role it is,
whether that role administers the schema (its owner, a member of its owner role, or a superuser, as PostgreSQL decides),
and whether the schema exists and is declared. A declaration inside a transaction, on another reference than the
session's, for another database than the gateway's, of a declared schema, or of an existing schema the role does not
administer is refused with its SQLSTATE and error code; a declaration of a schema that does not exist yet creates it
first; otherwise the schema is declared pass-through on the session's reference. Ending a declaration is refused inside
a transaction, for an undeclared schema, and for an existing schema the role does not administer. Its rules are the
scenarios of [schema_declaration_domain_service.feature](schema_declaration_domain_service.feature), run by
`SchemaDeclarationDomainServiceDomainAcceptanceTest`.

Needs: scn

# Route Each Statement by Its Schema's Configuration

`req~route-each-statement-by-its-schemas-configuration~1`

Every statement must take the route of the schemas it names, by their configuration: a schema configured as
pass-through, and a schema without a configuration, send the statement unchanged to their reference database, and an
unqualified name belongs to the session's schema. A route whose path does not exist yet must be refused with an error
code that names the issue adding it, never taken by another path. A statement the gateway cannot analyze is routed as a
write on the session's schema. A changed configuration routes the next statement, on every instance.

Status: proposed

Covers:
- `feat~statement-intake~1`

Needs: scn

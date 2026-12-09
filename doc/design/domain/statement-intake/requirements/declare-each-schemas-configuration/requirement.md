# Declare Each Schema's Configuration

`req~declare-each-schemas-configuration~1`

The owner of a schema, or the DBA, must be able to declare with SQL through the gateway how the gateway treats the
schema, end the declaration, and list the declarations, from any PostgreSQL client and in the client's own session:
PostgreSQL decides who may declare a schema, a declaration runs outside a transaction on the session's own reference,
and every declaration and its end is audited with the client's role. A declaration routes the next transaction on
every instance; a schema without one passes through to the default reference.

Status: proposed

Covers:
- `feat~statement-intake~1`

Needs: scn

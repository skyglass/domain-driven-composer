# Declare Each Schema's Configuration

`req~declare-each-schemas-configuration~2`

A schema needs no declaration: the DBA creates it with its roles and grants, and the gateway passes it through to the
session's reference. A client that sends a removed declaration statement, `CREATE GATEWAY SCHEMA` or `DROP GATEWAY
SCHEMA`, is refused with an error code whose mitigation says so, and nothing changes. Every client logged in through the
gateway must be able to list with SQL the replicable declarations and the buffered registrations of its session's
reference that its role may use, and sees who declared a schema only when that is the client itself.

Status: proposed

Covers:
- `feat~statement-intake~1`

Needs: scn

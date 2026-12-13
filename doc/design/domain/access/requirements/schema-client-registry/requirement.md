# Schema Client Registry

`req~schema-client-registry~1`

One versioned access model shall declare a Keycloak client
for a schema with its existing PostgreSQL user, schema role, and declared
access-model release before the client can use the schema. It shall store no
credential, grant, or impersonation target, and permit one owner per schema.
The gateway shall keep the client's statement policy for each declared schema,
set by an administrator and requiring a matching version for changes; a client
without a set policy has the deny-by-default policy.
After administrators apply the Keycloak and PostgreSQL configuration, readiness shall refuse to
be ready when the registry and deployed client identity, grants, or schema owner
disagree, or when the gateway's own login may act as another role; it shall not repair them.

Status: proposed

Covers:
- `feat~access~1`

Needs: scn

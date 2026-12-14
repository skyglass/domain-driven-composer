# Client Authorization

`req~client-authorization~1`

A client must reach PostgreSQL through the gateway only while its account at the identity provider is enabled and holds
the role `ddc-gateway-client`: checked at login, at every renewal of its token, and, for a password login that has no
token, before the login is relayed and again every admission interval on the instance that holds the session.
Admission can only refuse, and a refused client gets the answer of a wrong password. Once connected, only the grants
of the client's own database role decide what it may do; PostgreSQL refuses what they do not allow, with its own
answer. The operator is alerted when one client is refused again and again.

Status: proposed

Covers:
- `feat~access~1`

Needs: scn

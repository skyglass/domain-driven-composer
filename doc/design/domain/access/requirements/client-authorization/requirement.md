# Client Authorization

`req~client-authorization~1`

Before accepting a statement, the gateway shall require both a matching
authenticated client schema role and a fresh grant-snapshot decision that the
client's PostgreSQL user has every required object privilege. It shall refuse a
missing role, missing privilege, or stale snapshot without exposing statement
text or credentials.

Status: proposed

Covers:
- `feat~access~1`

Needs: scn

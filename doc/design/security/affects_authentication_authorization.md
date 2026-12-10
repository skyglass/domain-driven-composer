# Affects Authentication / Authorization

Yes. The gateway forwards each client's own login to PostgreSQL (ADR-58): a SCRAM password login is relayed, and an OpenID token is forwarded as OAUTHBEARER and checked by PostgreSQL's validator module; PostgreSQL's grants decide, and Keycloak only admits (ADR-145).

## Main Threats

### The Gateway Acts With Rights of Its Own
`thrt~gateway-acts-with-rights-of-its-own~1`

A gateway that logs in with a role of its own, or switches to a client's role, would let a compromised instance read or write any client's data. Threat model: row T1.

Status: proposed

Covers:
- `constr~gateway-acts-for-no-one~1`

Needs: dsn

### A Token Issued for Another Purpose Logs In
`thrt~a-token-issued-for-another-purpose-logs-in~1`

The chosen validator module does not check a token's audience, so a valid token the realm issued to another client could open a database session. Threat model: row T2.

Status: proposed

Covers:
- `req~log-in-with-an-openid-token~1`

Needs: dsn

### A Token Session Outlives Its Token
`thrt~a-token-session-outlives-its-token~1`

PostgreSQL checks a token only at login (`probe-postgresqls-openid-login`), so a session keeps its role's rights after
its token expires, or after Keycloak disables the client or the person, until the session ends. Threat model: row T9.
The gateway ends a forwarded token's session at its expiry and a client-secret session when its renewal is refused
(ADR-169); a session of a client or person disabled before its token expires waits for the admission check
(`authorize-clients-with-keycloak-roles-and-postgresql-grants`).

Status: proposed

Covers:
- `req~log-in-with-an-openid-token~1`

Needs: dsn

## Required Controls

* forward the client's own login; never hold a role that can act as a client
* let PostgreSQL decide every right; Keycloak can only refuse
* accept only tokens that carry the database-only scope
* end a token session when its token can no longer be renewed

## Mitigations

| Threat | Decisions |
|---|---|
| `thrt~gateway-acts-with-rights-of-its-own~1` | ADR-58 `dsn~forwarded-client-login~1`, ADR-145 `dsn~postgresql-authorizes-keycloak-admits~1` |
| `thrt~a-token-issued-for-another-purpose-logs-in~1` | ADR-164 `dsn~database-only-scope-for-token-logins~1` |
| `thrt~a-token-session-outlives-its-token~1` | ADR-169 `dsn~gateway-ends-token-sessions~1` |

## Residual Risk and Open Threats

* `thrt~a-token-session-outlives-its-token~1`: a client or person disabled in Keycloak keeps its session until its
  token expires, at most the token's lifetime (5 minutes in the test realm), until
  `authorize-clients-with-keycloak-roles-and-postgresql-grants` ends it at the admission check.
* Token logins rest on a validator module that is still marked experimental (`probe-postgresqls-openid-login`).

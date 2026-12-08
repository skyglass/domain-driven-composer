<!-- Kept current by the maintain-security-considerations skill; issue write-the-threat-model completes it. -->
# Authentication and Authorization

Yes.

The gateway forwards each client's own login to PostgreSQL (ADR-58): a SCRAM password login is relayed, and an OpenID
token is forwarded as OAUTHBEARER and checked by PostgreSQL's validator module. PostgreSQL's grants decide, Keycloak only
admits (ADR-145), and the gateway holds no rights of its own on client data.

## Threats

### The Gateway Acts With Rights of Its Own
`thrt~gateway-acts-with-rights-of-its-own~1`

A gateway that logs in with a role of its own, or switches to a client's role, would let a compromised instance read or write any client's data.

Status: proposed

Needs: dsn

### A Token Issued for Another Purpose Logs In
`thrt~a-token-issued-for-another-purpose-logs-in~1`

The chosen validator module does not check a token's audience, so a valid token that the realm issued to another client could open a database session.

Status: proposed

Needs: dsn

## Required Controls

* forward the client's own login; never hold a role that can act as a client
* let PostgreSQL decide every right; Keycloak can only refuse
* accept only tokens that carry the database-only scope

## Mitigations

* `dsn~forwarded-client-login~1` (ADR-58) and `dsn~postgresql-authorizes-keycloak-admits~1` (ADR-145) mitigate
  `thrt~gateway-acts-with-rights-of-its-own~1`.

### Token Logins Need a Database-Only Scope
`dsn~database-only-scope-for-token-logins~1`

`pg_hba.conf`'s `oauth` line requires the scope `ddc-database`, which the realm grants only to clients that may log in
to the database, because the validator does not check the audience (`probe-postgresqls-openid-login`, maintainer,
2026-12-08). A token without the scope is refused.

Status: proposed

Covers:
- `thrt~a-token-issued-for-another-purpose-logs-in~1`

## Applicable Questions

* How does a client authenticate, and what reaches PostgreSQL?
* Can the gateway act for a client, or with rights of its own?
* Which claims of a token are checked, and by whom?

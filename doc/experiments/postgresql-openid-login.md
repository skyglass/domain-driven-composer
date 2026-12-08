# What a Token Login to PostgreSQL Rests On

Whether PostgreSQL 18 can authenticate a client with a Keycloak token, map its subject to a role, and let that role's
grants decide, measured on 2026-12-08 (`probe-postgresqls-openid-login`). It informs ADR-61
(`dsn~pluggable-openid-provider~1`), ADR-145, and ADR-164, and the requirement
`log-in-with-an-openid-token-through-the-postgresql-protocol`.

## How it was measured

`PostgresqlOpenidLoginProbeIT` (tags `ReverseProxy` and `Slow`) starts PostgreSQL 18 from the test image of
`PostgresqlOpenidImage`: `postgres:18` with Percona's `pg_oidc_validator` 1.1.0 (Apache-2.0, pinned commit `ba9c4cb`)
and `libpq-oauth`, built once and tagged by the hash of its Dockerfile. PostgreSQL accepts only TLS with the test CA's
certificate and loads the validator (`oauth_validator_libraries=pg_oidc_validator`):

```text
hostssl all all all oauth issuer=https://keycloak:8443/realms/ddc scope="ddc-database" map=ddc
```

`pg_ident.conf` maps the subject of `bank-app`'s service account to the role `bank_app`, and ben's to `ben`. Both roles
may read the table `granted`, not `withheld`. The shared Keycloak (`KeycloakFixture`) serves the realm `ddc` over HTTPS
with the test CA. Every driver connects with `sslmode=verify-full` through the verified `RecordingPostgresqlProxy`,
which records the messages. Telemetry is off in every container (`constr~no-internal-telemetry~1`).

* **pgx** (`probe.go`) logs in once per case with `OAuthTokenProvider`, as `user=bank_app`, and runs `current_user`, a
  read of `granted`, and a read of `withheld`.
* **psql** logs in as ben through libpq's device authorization flow with the public client `ddc-console`: libpq prints
  a user code, the test approves it through Keycloak's login form as a person would (`KeycloakFixture.approveDevice`),
  and libpq polls for the token.
* The tokens: real ones of the realm, and ones signed with the realm's pinned key that differ in one claim.

## Results

`PostgresqlOpenidLoginProbeIT`, run locally on 2026-12-08 in 117 s with PostgreSQL 18.7, Keycloak 26.7.5, pgx v5.13.0,
`psql` 18.7, and psycopg 3.2.6 on libpq 19.0:

| Case | Token | Result |
|---|---|---|
| `bank-app` | the realm's, `client_credentials` with scope `ddc-database` | logs in as `bank_app`; `granted` read, `withheld` refused (`42501`) |
| `bank-app-without-scope` | the realm's, without `ddc-database` | refused: `Access token contains no scopes` |
| `statement-worker` | the realm's, of another client without the scope | refused: no scope |
| `other-audience` | pinned key, `aud` `elsewhere` | **logs in** as `bank_app` (DB-3) |
| `session-outlives-token` | pinned key, expires 60 s after signing | logs in; the statements run 70 s later, after the expiry |
| `expired` | pinned key, expired | refused: `token expired` |
| `foreign-issuer` | pinned key, another `iss` | refused: `claim value does not match expected value` |
| `unmapped-subject` | pinned key, a subject without a mapping | refused: `no match in usermap "ddc"` |
| `tampered` | the realm's, signature changed | refused: `failed to verify signature` |
| `psql-device-flow` | device flow of `ddc-console`, approved as ben | logs in as `ben`; `granted` read, `withheld` refused |
| `psycopg-device-flow` | as `psql` | logs in as `ben`; `granted` read, `withheld` refused |

Every login was offered only `OAUTHBEARER`. The client sees `28000 OAuth bearer authentication failed for user
"bank_app"` (pgx: `OAuth authentication failed: invalid_token`); the reasons above are only in PostgreSQL's log.

**libpq connects twice.** `psql` and psycopg first connect without a token; PostgreSQL answers with its issuer and
scope and ends the connection with `28000`. libpq then runs the device flow and connects again with the token. pgx,
with its token callback, connects once.

## Answers

| Question | Answer |
|---|---|
| Does the validator check the signature? | Yes, by `kid` from the issuer's JWKS: a tampered token is refused (`failed to verify signature`). |
| The issuer? | Yes: `claim value does not match expected value`. |
| The expiry? | Yes: `token expired`. |
| The scope? | Yes: a token without `ddc-database` is refused (`Access token contains no scopes`), also a real token of another client of the realm (`statement-worker`). |
| Which audience does it require? | **None**: it does not read `aud` (DB-3). The database-only scope `ddc-database` takes its place (ADR-164), so the realm needs no audience mapper. |
| Does `current_user` name the mapped role? | Yes: `bank_app` for the service account, `ben` for the person. |
| Do the role's grants decide? | Yes: `granted` is read, `withheld` is refused with `permission denied`. |
| How does a refused login read? | `28000 OAuth bearer authentication failed for user "bank_app"`; the reason (no scope, expired, unmapped) only in PostgreSQL's log, never to the client. |
| What happens when a session's token expires? | Nothing: PostgreSQL checks the token only at login. A session whose 60 s token expired kept running its statements after 70 s (`session-outlives-token`). Ending sessions on revocation is the gateway's job, not PostgreSQL's. |
| Does a refresh token work? | PostgreSQL never sees one: each login carries an access token, and the client refreshes it with Keycloak before its next login. A session needs no refresh, since its token is checked only at login. |
| Which drivers log in with a token? | pgx with its token callback; `psql` through the device flow, with `libpq-oauth` (DB-4) and an HTTPS issuer (DB-5). The JDBC driver offers no OAUTHBEARER (`doc/experiments/driver-protocol.md`). psycopg 3.2.6 through the same device flow, with Debian's psycopg on the system libpq 19. |
| Is the image built once? | A second run reuses `ddc-test-postgresql-openid:<hash>` instead of building it again. The image of 03:25 served every later run of 2026-12-08 without a build. |

## Managed services

Whether a customer can load a validator module decides what the requirement reports when none is loaded
(`constr~managed-postgresql-supported~1`). From the providers' documentation on 2026-12-08:

| Service | Validator module |
|---|---|
| Azure Database for PostgreSQL, Flexible Server | lists the server parameter `oauth_validator_libraries` (allowed characters `[A-Za-z0-9._,]*`), for its own Entra ID validator; a customer's module cannot be installed |
| Amazon RDS and Aurora PostgreSQL | nothing found: no `oauth_validator_libraries` parameter, IAM authentication instead |
| Google Cloud SQL for PostgreSQL | nothing found: IAM database authentication instead |

So a managed service gives a token login only with its own identity provider, if at all. Where PostgreSQL cannot check
the token, the gateway reports that token logins are unavailable for that database, and a client logs in with its
password.

## Conclusion

PostgreSQL 18 with `pg_oidc_validator` authenticates a client with a Keycloak token, maps its subject to a role, and lets
that role's grants decide, as ADR-145 assumes. Three things follow:

1. The realm gives the database its own scope, `ddc-database` (ADR-164), because the validator checks no audience.
2. PostgreSQL checks a token only at login, so the gateway ends sessions on revocation itself.
3. A client names the mapped role as its user (DB-6), and a libpq client's first connection without a token is part
   of its login, not a failure.

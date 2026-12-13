# Log In with an OpenID Token

A client can log into its database through the gateway with an access token of the installation's identity provider
(Keycloak first) instead of a database password. The client changes only its password: it gives its token as the
password, and the gateway sends the token to PostgreSQL with SASL `OAUTHBEARER`, which not every driver speaks itself.
PostgreSQL 18 checks the token with its validator module, maps the token's subject to the client's role, and that role's
grants decide, as for any other login (ADR-58, ADR-61). The gateway also checks the token's signature, issuer, and
expiry before PostgreSQL sees it; it can only refuse, never admit more than PostgreSQL does.

```shell
psql "host=gateway.bank.example port=5432 dbname=rewind-bank user=bank_app sslmode=verify-full sslrootcert=bank-ca.pem" \
     # password: the client's access token, with the scope ddc-database
```

A role with a database password keeps logging in with it: SCRAM runs between the client and PostgreSQL, the gateway
never sees the password. With the gateway's own certificate, the default, the client sets `channel_binding=disable`;
`channel_binding=require` works only where the gateway presents the database's own certificate (see
[Choosing the certificate](README.md#choosing-the-certificate)).

## The DBA's setup

1. **The validator.** Install PostgreSQL 18 with Percona's `pg_oidc_validator` and load it:
   `oauth_validator_libraries = 'pg_oidc_validator'` in `postgresql.conf`.
2. **`pg_hba.conf`.** Let the token roles log in with tokens of the realm and the scope `ddc-database`, after the
   lines of the roles that keep their passwords, and refuse connections without TLS:

   ```text
   hostssl all ben     all scram-sha-256
   hostssl all all     all oauth issuer=https://keycloak.bank.example/realms/ddc scope="ddc-database" map=ddc
   hostnossl all all   all reject
   ```

   The validator checks the signature, the issuer, the expiry, and the scope, not the audience, so the scope
   `ddc-database` is what admits a token to the database (ADR-164). PostgreSQL fetches the realm's keys itself and
   needs to trust the realm's CA.
3. **`pg_ident.conf`.** Map each client's subject to its role, one line per client; the subject of a client's service
   account is the user ID of `service-account-<client>` in the realm:

   ```text
   ddc 1b7f0c2e-...-bank-app-subject bank_app
   ddc 9a3d55e1-...-payments-feed-subject payments_feed
   ```

4. **Each client's role.** `CREATE ROLE bank_app LOGIN;` without a password, and the grants it needs, as
   [Set up the database](set-up-the-database.md) lists them. No gateway user is a member of a client's role.

## The gateway's settings

| Setting | Default | Meaning |
|---|---|---|
| `ddc.gateway.identity.issuer` | none | the realm's issuer, which every token names; token logins are unavailable without it |
| `ddc.gateway.identity.realm-url` | the issuer | the realm's address as the gateway reaches it, for its keys and client tokens |
| `ddc.gateway.identity.trust` | the JVM's CAs | a secret reference to the PEM certificates of the realm's CA |
| `ddc.gateway.identity.provider` | `keycloak` | the identity provider plugin; `ddc-identity-keycloak` must be on the class path |
| `ddc.gateway.identity.database-scope` | `ddc-database` | the scope the gateway asks for a client's token in `client-secret` mode |
| `ddc.gateway.protocol.password-logins` | `postgresql` | `postgresql`: the password of a token role is its access token; `client-secret`: it is the client's secret, the user is the client ID, and the gateway gets the client's token from the realm |

Readiness (`/actuator/health/readiness`) reports `tokenLogins` with `available: false` and the reason (`E-GW-39`) when
no plugin or issuer is configured; the instance stays ready, and password logins go on.

## How long a token session lasts

PostgreSQL checks a token only at login, so the gateway ends a session when its token expires (`E-GW-35`, SQLSTATE
`08006`). Keep a connection pool's maximum connection lifetime below the token's lifetime: 5 minutes in the test realm.
In `client-secret` mode the gateway renews the client's token before it expires, 30 seconds before or halfway there for
a shorter token, and the session goes on; when the realm refuses the renewal, the session ends with `E-GW-36`.

## Refusals

| Refused when | SQLSTATE | Error code |
|---|---|---|
| the token is no token of the realm, is signed wrongly, or has expired; or the client secret is wrong | `28000` | `E-GW-34` |
| PostgreSQL refuses the token: it lacks the scope `ddc-database`, or its subject is not mapped to the role | `28000` | `E-PG-8` |
| the token of a session expired | `08006` | `E-GW-35` |
| the realm refused to renew a client-secret session's token | `08006` | `E-GW-36`, with the realm's reason in the gateway's log (`W-GW-40`) |
| token logins are not configured | `28000` | `E-GW-34`, with `E-GW-39` in the gateway's log and readiness |

The client's answer never names the token's subject. When PostgreSQL refuses a token, the gateway's log names the
subject for the DBA to map (`W-GW-37`).

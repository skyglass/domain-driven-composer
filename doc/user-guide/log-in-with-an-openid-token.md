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
| `ddc.gateway.protocol.admission` | `role` | `role`: Keycloak admits a client only while its account is enabled and holds `ddc-gateway-client`; `none`: every login PostgreSQL accepts is admitted |
| `ddc.gateway.protocol.admission-interval` | `PT5M` | how often each instance checks the accounts of its open password sessions |
| `ddc.gateway.identity.admission-client` | none | the gateway's own client that looks a password login's account up; its service account holds `view-users` of `realm-management` |
| `ddc.gateway.identity.admission-secret` | none | a secret reference (`file:`, `env:`, or `vault:`) to that client's secret |

Readiness (`/actuator/health/readiness`) reports `tokenLogins` with `available: false` and the reason (`E-DDC-39`) when
no plugin or issuer is configured; the instance stays ready, and password logins go on. It also reports `admission`,
`role` or `none`; without an identity provider, the admission is `none`.

## Who may log in: Keycloak admits, PostgreSQL authorizes

Keycloak decides only whether a client may reach the database through the gateway; the grants of the client's own
database role decide everything else (ADR-145). With `ddc.gateway.protocol.admission=role`, the default, the
administrator gives each client's account the realm role `ddc-gateway-client`. An access token proves the role itself,
so every client that issues tokens for the database puts it into them: a client with "Full scope allowed" off needs a
scope mapping of `ddc-gateway-client`, or admission refuses every token it issues.

* a token login is checked from the token's roles at login and at every renewal;
* a password login, such as ben's, is checked against his Keycloak account of the same name before the password
  reaches PostgreSQL;
* each instance checks the accounts of its open password sessions every `admission-interval`, and ends the sessions of
  an account that was disabled or lost the role (`E-DDC-76`).

A refused login gets the answer of a wrong password and never says why; the gateway's log says why. When one client is
refused 20 times within a minute, the gateway warns once (`W-DDC-78`) and counts it in
`ddc.gateway.login.repeated-refusals`.

## How long a token session lasts

PostgreSQL checks a token only at login, so the gateway ends a session when its token expires (`E-DDC-35`, SQLSTATE
`08006`). Keep a connection pool's maximum connection lifetime below the token's lifetime: 5 minutes in the test realm.
In `client-secret` mode the gateway renews the client's token before it expires, 30 seconds before or halfway there for
a shorter token, and the session goes on; when the realm refuses the renewal, the session ends with `E-DDC-36`.

## Log in with a refresh token

A person's tool, such as DBeaver or `psql`, can give her refresh token as the password instead of a short-lived access
token, and her session outlives one access token without a stored password. The gateway exchanges the refresh token at
the realm for her own access token, logs in to PostgreSQL with it, and renews it the same way, always with the newest
refresh token the realm returned. The refresh token stays in the session's memory only; no log, metric, or answer
carries it.

* Request the refresh token from a public client of the realm, such as `ddc-console`, with the scope
  `openid ddc-database`; the access token the gateway gets for it then carries the database scope. A confidential
  client's refresh token does not work, because the exchange would need the client's secret.
* `psql`: give the refresh token as the password, `PGPASSWORD="$REFRESH_TOKEN" psql "host=gateway dbname=… user=aria"`.
  `ddc-jdbc`: the connection property `refreshToken`.
* The session ends with `E-DDC-83` when the realm refuses a renewal: the refresh token expired, was revoked, or the
  person logged out. Log in again with a new refresh token.
* A refresh token bound with DPoP to the tool's own key cannot be renewed by the gateway, which lacks that key: it is
  refused at login with `E-DDC-84`.

## Refusals

| Refused when | SQLSTATE | Error code |
|---|---|---|
| the token is no token of the realm, is signed wrongly, or has expired | `28000` | `E-DDC-34` |
| a client secret is wrong, its client is unknown or disabled, or its account lacks `ddc-gateway-client`: the answer of a wrong password, the same for all | `28P01` | `E-DDC-81`, with the reason in the gateway's log |
| PostgreSQL refuses the token: it lacks the scope `ddc-database`, or its subject is not mapped to the role | `28000` | `E-PG-8` |
| the token of a session expired | `08006` | `E-DDC-35` |
| the realm refused to renew a client-secret session's token | `08006` | `E-DDC-36`, with the realm's reason in the gateway's log (`W-DDC-40`) |
| a refresh token is expired, revoked, or unknown, or its account is disabled or lacks `ddc-gateway-client`: the answer of a wrong password, the same for all | `28P01` | `E-DDC-82`, with the reason in the gateway's log |
| the realm refused to renew a refresh-token session's token | `08006` | `E-DDC-83` |
| a refresh token is bound with DPoP to the tool's key | `28000` | `E-DDC-84` |
| token logins are not configured | `28000` | `E-DDC-34`, with `E-DDC-39` in the gateway's log and readiness |
| the token's account lacks `ddc-gateway-client` | `28000` | `E-DDC-34` |
| a password login's account is unknown, disabled, or lacks `ddc-gateway-client` | `28P01` | `E-DDC-74`, the answer of a wrong password |
| Keycloak cannot be asked about a password login's account | `28P01` | `E-DDC-75`: log in again later |
| an open password session's account was disabled or lost the role | `08006` | `E-DDC-76` |
| a client-secret session's renewed token lacks `ddc-gateway-client` | `08006` | `E-DDC-80` |

The client's answer never names the token's subject. When PostgreSQL refuses a token, the gateway's log names the
subject for the DBA to map (`W-DDC-37`).

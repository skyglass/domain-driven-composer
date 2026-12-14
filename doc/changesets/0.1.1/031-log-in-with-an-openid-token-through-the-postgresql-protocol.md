# GH-31 Log In with an OpenID Token Through the PostgreSQL Protocol

**Milestone:** OS-1

## Goal

Make PostgreSQL the authority over who a client is and what it may do: the gateway forwards every login a client already
uses, PostgreSQL authenticates it, maps it to its role, and that role's grants decide; Keycloak issues the tokens and
can only refuse a client (maintainer, 2026-12-07, after the reference setup: "gateway delegates authorization to
database and use keycloak as authorization server").

## Design (proposed, to be confirmed with the maintainer)

* **Every login forwarded, nothing changed for the client:** a SCRAM password login is relayed end to end (ADR-58); an
  OpenID access token is forwarded to PostgreSQL 18 with SASL OAUTHBEARER, where the validator module of
  `probe-postgresqls-openid-login` checks it and `pg_ident.conf` maps its subject to the client's role.
* **The token is always the password (maintainer, 2026-12-10):** the gateway cannot tell which driver connects, and
  the PostgreSQL JDBC driver offers no OAUTHBEARER, so when PostgreSQL offers a login only OAUTHBEARER, the gateway asks
  the client for a cleartext password over TLS and sends it to PostgreSQL as the OAUTHBEARER token. Every driver logs
  in the same way; a person using `psql` passes the token as `PGPASSWORD` instead of libpq's device flow.
* **Password logins, one kind per installation:** a user and a password arrive the same way for a database password and
  for a client secret, so `ddc.gateway.protocol.password-logins` decides: `postgresql` (default) relays them to
  PostgreSQL; `client-secret` exchanges the secret at Keycloak for the client's token (client credentials grant) and
  logs into PostgreSQL with it. The user is both the Keycloak client ID and the PostgreSQL role: the DBA names the
  client after its role (`payments_feed`), so the gateway keeps no map (maintainer, 2026-12-10). A client whose tokens are DPoP-bound, such as `payments_feed`, gets its token
  with a DPoP proof of a key the gateway generates for the session; PostgreSQL's validator ignores the binding. A password never reaches a system it was not meant for (ADR-58, ADR-136).
* **Three layers, each with one owner:** identity is Keycloak's (tokens, disabled accounts, sessions); admission is
  Keycloak's and can only refuse (`authorize-clients-with-keycloak-roles-and-postgresql-grants`); grants are
  PostgreSQL's alone, and Keycloak's roles never grant a right on data.
* **The token as it is:** the gateway checks a forwarded token's signature, issuer, and expiry as extra proof that can
  only refuse. The validator checks no audience (DB-3), so `pg_hba.conf` requires the database-only scope
  `ddc-database` (ADR-164); no token exchange.
* **The client's role from PostgreSQL:** the gateway learns it from the session (`current_user`), never from a map of
  its own; PostgreSQL's audit names the real role.
* **A long session and its token (G1, maintainer, 2026-12-10, after the reference project):** PostgreSQL checks a token
  only at login (`probe-postgresqls-openid-login`), and the protocol cannot authenticate again inside a session, so:
  a session that logged in with a forwarded access token ends when that token expires, with an error code whose
  mitigation tells a pool to keep its connections' lifetime below the token's (HikariCP `maxLifetime`, psycopg's and
  pgx's pool settings, in the user guide); a client-secret session's token is renewed by the gateway itself before it
  expires, and the session goes on. Ending sessions of clients Keycloak no longer admits is
  `authorize-clients-with-keycloak-roles-and-postgresql-grants` (G2).
* **No delegation:** the gateway holds no role that can act as a client (`SET ROLE`); readiness stays down while a
  gateway user is a member of a client role, naming it.
* **A refused login for an unknown subject** tells the operator, never the client, which subject to map, so the DBA can
  copy it.
* **A refused token login teaches:** PostgreSQL tells the client only `OAuth bearer authentication failed`; the gateway
  answers with an error code whose mitigation names what to check (the scope `ddc-database`, the token's expiry, the
  mapping of its subject) without revealing which one failed (`answer-errors-with-codes-and-mitigations`).
* **No validator, no token login:** on a database without a validator module, which managed services may not allow
  (`probe-postgresqls-openid-login`, `constr~managed-postgresql-supported~1`), readiness reports token logins as
  unavailable with an error code whose mitigation names `password-logins=postgresql`, and the user guide says which
  managed services support them (maintainer, 2026-12-08).
* `ddc-identity-spi` keeps the provider replaceable (ADR-61); `ddc-identity-keycloak` is the first.

## Dependencies

* `pass-postgresql-statements-through-with-the-clients-own-login`
* `share-a-real-keycloak-and-vault-in-the-test-environment`
* `probe-postgresqls-openid-login`

## Demo Slice (Rewind Bank)

`bank-app` logs in with its Keycloak token and works as the role `bank_app`; Ben logs in with his database password;
`payments-feed` logs in with its client ID and secret on an installation set to `client-secret`.

## Acceptance Criteria

* The scenarios of `req~log-in-with-an-openid-token~1` pass in the Cucumber suite: the real use case and the PostgreSQL
  plugin's login forwarder, on stand-ins of the realm and of PostgreSQL's token check, with a clock the scenario moves,
  as the reference project tests its protocol logins; a contract test proves the realm's stand-in against the real
  Keycloak (maintainer, 2026-12-10).
* One end-to-end test (`Keycloak`, `Slow`) proves through the gateway, against the real Keycloak and PostgreSQL 18 with
  its validator: a token as password with its role's grants, an expired token, a token without the scope, an unmapped
  subject, a SCRAM login with channel binding, a client-secret login, and a session that ends when its token expires; a
  client-secret session's renewal is proven by its scenario. The shared database stays unchanged (maintainer, 2026-12-10).
* `current_user` of every session is the client's own role, and no gateway user is a member of a client role.
* Without an identity provider plugin or issuer, readiness reports token logins as unavailable, with its error code and
  mitigation.
* ADR-58, ADR-61, and ADR-169 are `draft`, each with `Needs` and a test traced to it.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Specify the requirement and its scenarios (`@pending` first).
- [x] Write the OAUTHBEARER forwarding, the password-logins setting, and the client-secret exchange.
- [x] Prove each login kind through the gateway on the real Keycloak; through Traefik in
      `serve-the-postgresql-protocol-through-traefik-and-drain-it` (G5, maintainer, 2026-12-09).
- [x] Write the DBA's guide page: `pg_hba.conf`, the validator, `pg_ident.conf`, and each client's role.
- [x] Promote ADR-58, ADR-61, and ADR-169 to `draft`.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The scenarios pass in the Cucumber suite on stand-ins; a contract test proves the realm's stand-in against the real Keycloak | `GatewayCucumberIT`: the 8 scenarios of `req~log-in-with-an-openid-token~1` (`TokenLoginAdmitterUseCaseAcceptanceTest`, `[at -> scn~...]`) on `StandInIdentityProvider`, `StandInDatabase`, and `ScenarioLoginTimer`, 40 scenarios in all: passed; `IdentityProviderContractTest` run by `StandInIdentityProviderContractTest` (4 tests) and `KeycloakIdentityProviderContractIT` (4 tests, real Keycloak): passed | Verified |
| One end-to-end test through the gateway against the real Keycloak and PostgreSQL 18 with its validator; the shared database unchanged | `TokenLoginThroughTheGatewayIT` (`Keycloak`, `Slow`, 5 tests: token as password with its grants, an expired token refused with E-DDC-34, no scope and an unmapped subject refused with E-PG-8, SCRAM with `channelBinding=require`, the session ended with SQLSTATE 08xxx and E-DDC-35) and `ClientSecretLoginThroughTheGatewayIT` (`payments_feed` with its secret): passed, in their own PostgreSQL 18 container (`OpenidReferenceDatabase`); the renewal is proven by its scenario | Verified |
| `current_user` is the client's own role, and no gateway user is a member of a client role | `TokenLoginThroughTheGatewayIT.aTokenGivenAsThePasswordRunsAsTheClientsRoleWithItsGrants` (`current_user` = `bank_app`, `withheld` refused with 42501, no member of `bank_app` or `payments_feed` in `pg_auth_members`); `ClientSecretLoginThroughTheGatewayIT` (`current_user` = `payments_feed`) | Verified |
| Without a plugin or issuer, readiness reports token logins as unavailable with its code and mitigation | `IdentityProviderConfigurationTest.refusesEveryTokenLoginAndReportsWhyWhenNoIssuerIsSet` (health UP, `available: false`, reason E-DDC-39) and `namesTheMissingPluginWhenNoneOnTheClassPathHasItsName`: passed | Verified |
| ADR-58, ADR-61, and ADR-169 are `draft`, each with `Needs` and a test traced to it | `doc/design/architecture_decisions.md`: all three `Status: draft` with `Needs: impl, utest, itest`; `utest` and `itest` tags on `dsn~forwarded-client-login~1` (13 tags), `dsn~pluggable-openid-provider~1` (14), `dsn~gateway-ends-token-sessions~1` (7); the trace found no defects (1012 items) | Verified |
| The demo slice's documents or generated artifacts exist and are traced | `bank_app` with its token, `ben` with his password and `payments_feed` with its client secret in `OpenidReferenceDatabase` and the two end-to-end tests; the DBA's guide page `doc/user-guide/log-in-with-an-openid-token.md` | Verified |

The modularity baseline (ADR-54) rises for `access.efferentCoupling` from 0 to 1 and the whole NCCD from 0.636 to 0.727:
the access context now uses the shared kernel of the gateway's root package (`BackgroundWork` for the login timer,
`SecretStore` and `TrustedCertificates` for the realm's TLS trust), as intake already does, instead of copying them.
`ddc-database-spi` depends on `ddc-identity-spi` for the redacting `AccessToken` of ADR-136 (maintainer, 2026-12-10).
A refused renewal of a client-secret session is logged as W-DDC-40; the unit tests record the operator's log instead of
printing it.

## Trace Targets

* req~log-in-with-an-openid-token~1
* dsn~pluggable-openid-provider~1
* dsn~forwarded-client-login~1
* dsn~gateway-ends-token-sessions~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this issue, `doc/changesets/0.1.1/027-pass-postgresql-statements-through-with-the-clients-own-login.md`,
`doc/changesets/0.1.1/013-share-a-real-keycloak-and-vault-in-the-test-environment.md`,
`doc/changesets/0.1.1/017-probe-postgresqls-openid-login.md`, `doc/changesets/0.1.2/060-authorize-clients-with-keycloak-roles-and-postgresql-grants.md`,
`doc/design/postgresql_database_issues.md` (DB-3), `doc/design/architecture_decisions.md` (ADR-58, ADR-61, ADR-164), the scenarios of the
requirement it traces, and the reference project's decision on protocol logins with tokens.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion names its requirement, decisions, or check | |
| trace-targets-exist | REQUIRED | PASS | the requirement and both decisions under Trace Targets exist | |
| dependencies-done | REQUIRED | PASS | GH-27, GH-13, and GH-17 are completed changesets | |
| open-questions-resolved | REQUIRED | PASS | G1 (a token session's lifetime) and G2 (admission belongs to 013.2) confirmed on 2026-12-10 | |
| scope-stays-in-bounds | FLAG | PASS | the admission check moved to its owner, 013.2 | |
| failure-paths-tested | FLAG | PASS | expired token, refused subject, missing validator, token expiry in a session | |
| scales-without-architecture-change | FLAG | PASS | no state in an instance: the role comes from PostgreSQL, the token from the client | |
| events-stay-the-source-of-truth | FLAG | PASS | phase 1 of the build order: no aggregate state | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1 of the build order; configuration in plain SQL until phase 3 | |

Product review: PASS - `bank-app` logs in with its own Keycloak token and works as `bank_app`; signal: `current_user`
and PostgreSQL's audit naming the real role.

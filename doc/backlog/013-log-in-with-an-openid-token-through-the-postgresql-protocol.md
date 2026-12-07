# Log In with an OpenID Token Through the PostgreSQL Protocol

**Milestone:** OS-1

## Goal

Admit logins with OpenID access tokens through a pluggable identity provider, Keycloak first.

## Design (proposed, to be confirmed with the maintainer)

* `ddc-identity-spi`: `TokenValidator` and `SubjectMapping`; `ddc-identity-keycloak` validates against the realm's keys, with cached signing keys refreshed on an unknown key ID.
* The PostgreSQL plugin accepts SASL OAUTHBEARER (libpq 18) and, for older drivers, the token as password; the gateway validates the token and forwards the login of the mapped role (ADR-61).
* Without an identity plugin, only forwarded password logins are accepted.
* An application may also log in with its client ID as the user and its client secret as the password: the gateway
  gets the client's token from Keycloak (client credentials grant), renews it before it expires, and never stores or
  logs the secret (ADR-58, ADR-136).
* Protocol tokens carry the audience `ddc-gateway-protocol`; REST API tokens are refused on the protocol and protocol
  tokens by the REST API (ADR-61). The REST API is an OAuth2 resource server of the same realm on Jetty behind Traefik.

## Dependencies

* `pass-postgresql-statements-through-with-the-clients-own-login`
* `share-a-real-keycloak-and-vault-in-the-test-environment`

## Demo Slice (Rewind Bank)

`bank-app` logs in with a Keycloak token.

## Acceptance Criteria

* The scenarios of `token-login-admitter` pass against Keycloak (tagged `Keycloak`, `Slow`).
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [ ] Write the SPI, the Keycloak plugin, and the OAUTHBEARER exchange.
- [ ] Extend `ProtocolThroughTraefikIT` with the real Keycloak: a token login through Traefik, the audience refusals in
      both directions, a session that ends when its token expires, and a client-secret login whose token is renewed.
- [ ] Promote ADR-61 to `draft`.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~log-in-with-an-openid-token~1
* dsn~pluggable-openid-provider~1
* dsn~forwarded-client-login~1

## Planning Audit

Overall: PENDING

Sources read: none yet; the first workflow step of this issue completes the audit.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PENDING | | |
| trace-targets-exist | REQUIRED | PENDING | | |
| dependencies-done | REQUIRED | PENDING | | |
| open-questions-resolved | REQUIRED | PENDING | | |
| scope-stays-in-bounds | FLAG | PENDING | | |
| failure-paths-tested | FLAG | PENDING | | |
| scales-without-architecture-change | FLAG | PENDING | | |
| events-stay-the-source-of-truth | FLAG | PENDING | | |
| built-as-the-gateways-own-client | FLAG | PENDING | | |

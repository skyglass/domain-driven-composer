# Log In with an OpenID Token Through the PostgreSQL Protocol

**Milestone:** OS-1

## Goal

Admit logins with OpenID access tokens through a pluggable identity provider, Keycloak first.

## Design (proposed, to be confirmed with the maintainer)

* `ddc-identity-spi`: `TokenValidator` and `SubjectMapping`; `ddc-identity-keycloak` validates against the realm's keys, with cached signing keys refreshed on an unknown key ID.
* The PostgreSQL plugin accepts SASL OAUTHBEARER (libpq 18) and, for older drivers, the token as password; the gateway validates the token and forwards the login of the mapped role (ADR-61).
* Without an identity plugin, only forwarded password logins are accepted.

## Dependencies

* `pass-postgresql-statements-through-with-the-clients-own-login`

## Demo Slice (Rewind Bank)

`bank-app` logs in with a Keycloak token.

## Acceptance Criteria

* The scenarios of `token-login-admitter` pass against Keycloak (tagged `Keycloak`, `Slow`).
* The demo slice works at its test level, and its scenarios are no longer `@pending`.

## Tasks

- [ ] Write the SPI, the Keycloak plugin, and the OAUTHBEARER exchange.
- [ ] Promote ADR-61 to `draft`.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~log-in-with-an-openid-token~1
* dsn~pluggable-openid-provider~1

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

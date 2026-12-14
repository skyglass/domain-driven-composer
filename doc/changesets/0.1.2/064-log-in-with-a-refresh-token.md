# GH-64 Log In with a Refresh Token

**Milestone:** OS-1

## Goal

Let a person's tool, such as DBeaver or `psql`, log in through the gateway with a refresh token instead of a short-lived
access token, so that a session outlives one access token without a stored password (from the reference project's
token logins, adopted for PostgreSQL, maintainer, 2026-12-13).

## Design (proposed, to be confirmed with the maintainer)

* A login names a refresh token (in `ddc-jdbc` a `refreshToken` property; through the PostgreSQL protocol the password
  of a token role, which the identity provider plugin classifies as a refresh token, ADR-205); the gateway exchanges it
  at the provider's token endpoint for the person's own access token and logs in to PostgreSQL with it, so the gateway
  still acts for no one (ADR-145). PostgreSQL accepts only access tokens, so the gateway exchanges the refresh token,
  where the reference project's database exchanges it itself.
* The exchange names the client that issued the refresh token, read from its `azp` claim; the provider refuses a
  mismatch. Only refresh tokens of public clients, such as `ddc-console`, work: a confidential client's exchange needs
  its secret.
* With refresh-token rotation (Keycloak's "revoke refresh token"), each renewal returns a new refresh token; the
  session keeps the newest one and renews with it.
* A refused refresh-token login (expired, revoked, unknown, a disabled account, an account without
  `ddc-gateway-client`) gets the answer of a wrong password (`28P01`, a new error code like `E-DDC-81`), the same for
  all, with the reason only in the gateway's log (`thrt~a-login-refusal-reveals-accounts~1`); admission checks the
  exchanged token's roles at login and at every renewal (ADR-145).
* The tool requests the refresh token with `scope=openid ddc-database`, so that the exchanged access token carries the
  database scope (ADR-164). A refresh token bound with DPoP to the tool's key cannot be renewed by the gateway, which
  lacks that key: it is refused at login with a mitigation (`ddc-console` binds none today).
* The session renews its access token with the refresh token before the expiry (`dom~token-login~1`); a refresh token
  the provider refuses, because it expired, was revoked, or the person's session ended, ends the session with an error
  code and a mitigation.
* The gateway never logs or stores the refresh token; it lives only in the session's memory.
* **Security:** `affects_authentication_authorization.md` and `processes_sensitive_data.md`; a refresh token is a
  long-lived credential, so its exposure in logs or memory dumps is a threat with its mitigation.

## Dependencies

* `refuse-every-failed-protocol-login-alike-and-end-a-disabled-clients-session`

## Demo Slice (Rewind Bank)

Aria opens DBeaver with `ddc-jdbc` and her refresh token, works past the access token's five minutes, and her session
ends when she logs out of Keycloak.

## Acceptance Criteria

* A login with a valid refresh token runs as the person's own role, through `ddc-jdbc` and through the PostgreSQL
  protocol, against the real Keycloak (`Keycloak`, `Slow`).
* The session renews its access token with the newest refresh token, also with rotation on, and ends with an error
  code and a mitigation once the provider refuses it.
* An expired, revoked, or unknown refresh token, and one of a disabled account or an account without
  `ddc-gateway-client`, get the same wrong-password answer; a DPoP-bound refresh token is refused with a mitigation.
* The user guide names the scope to request, the public clients whose refresh tokens work, and the limits.
* No log line, metric, or error message contains the refresh token (a canary test).
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Specify the requirement's scenarios (`@pending` first), with the stand-in provider's refresh grant and its
      contract test against the real Keycloak.
- [x] Add the refresh grant and the token classification (ADR-205, promoted to `draft` with its tests) to the identity
      provider SPI and the Keycloak plugin, and the property to `ddc-jdbc`.
- [x] Update the security assessment (`maintain-security-requirements`).
- [x] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* `req~log-in-with-an-openid-token~1`, whose use case `uc~access.token-login-admitter~1` gets the refresh-token
  scenarios: a refresh token is one more OpenID token a client logs in with
* `dsn~identity-provider-classifies-a-token~1` (ADR-205)
* `dom~token-login~1`

## Planning Audit

Overall: PASS

Sources read: AGENTS.md, PLAN.md, ADR-61, ADR-145, ADR-164, ADR-169, ADR-205, the requirement
log-in-with-an-openid-token, the domain class token-login, the user guide `log-in-with-an-openid-token.md`,
`affects_authentication_authorization.md`, `config/keycloak/realm-ddc.json`, the reference project's forwarded logins
(2026-12-14)

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion becomes a scenario of `token-login-admitter` or a real-Keycloak test | |
| trace-targets-exist | REQUIRED | PASS | the requirement, `dom~token-login~1`, and ADR-205 exist | |
| dependencies-done | REQUIRED | PASS | GH-62 merged | |
| open-questions-resolved | REQUIRED | PASS | `open_issues.md` is empty; R1 to R5 confirmed (maintainer, 2026-12-14) | |
| scope-stays-in-bounds | FLAG | PASS | one login kind; offline tokens work as refresh tokens, DPoP-bound refresh tokens are refused | |
| failure-paths-tested | FLAG | PASS | expired, revoked, unknown, disabled, without the role, rotated, DPoP-bound | |
| scales-without-architecture-change | FLAG | PASS | one provider call per session and renewal, as for client secrets; the refresh token stays in the session's memory, so another instance cannot renew it, and a session lives on one instance | |
| events-stay-the-source-of-truth | FLAG | PASS | no new state; phase 1 | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1 of the build order | |

Synchronized with the reference project on 2026-12-14: it logs in with refresh tokens, which its database exchanges;
PostgreSQL accepts only access tokens, so here the gateway exchanges them.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| A valid refresh token runs as the person's own role, through `ddc-jdbc` and the PostgreSQL protocol, against the real Keycloak | `TokenLoginThroughTheGatewayIT.aPersonLogsInWithHerRefreshTokenAsHerOwnRole`, `ClientAuthorizationWithDdcJdbcThroughTraefikIT.aPersonLogsInWithHerRefreshTokenThroughDdcJdbc`; scenario `scn~access.token-login-admitter-exchanges-a-refresh-token~1` | Verified |
| The session renews with the newest refresh token, also with rotation on, and ends with an error code and a mitigation once the provider refuses it | `TokenLoginThroughTheGatewayIT.renewsARefreshTokenSessionAndEndsItWhenThePersonLogsOut` (real Keycloak, 10 s token, `E-DDC-83` after logout); `KeycloakIdentityProviderContractIT.returnsTheNewestRefreshTokenWhenTheRealmRotatesThem`; scenarios `...-renews-with-the-newest-refresh-token~1` and `...-ends-a-refresh-token-session-the-provider-refuses~1`; `TokenLoginAdmitterUseCaseTest.exchangesARefreshTokenAndRenewsWithTheNewestOne` | Verified |
| A revoked refresh token, a disabled account, and an account without the role get the same wrong-password answer; a DPoP-bound refresh token is refused with a mitigation | scenario `scn~access.token-login-admitter-refuses-every-failed-refresh-token-like-a-wrong-password~1` (3 examples, `28P01`, `E-DDC-82`); `scn~access.token-login-admitter-refuses-a-bound-refresh-token~1` (`E-DDC-84`); `KeycloakIdentityProviderTest.tellsARefreshTokenAnOfflineTokenAndABoundOneFromAnAccessToken` | Verified |
| No log line, metric, or error message contains the refresh token | the canary step of `scn~access.token-login-admitter-exchanges-a-refresh-token~1` (log, database, answer); `RefreshToken` prints `***` (`IdentityProviderContractTest.exchangesARefreshTokenForAnAccessTokenThatTheCheckAccepts`) | Verified |
| The user guide names the scope, the public clients, and the limits | `log-in-with-an-openid-token.md`, "Log in with a refresh token" and the refusal rows; `connect-with-the-jdbc-driver.md`, `refreshToken` | Verified |
| The demo slice's documents exist and are traced | the five scenarios trace to `req~log-in-with-an-openid-token~1` and `uc~access.token-login-admitter~1`; ADR-205 is `draft` with `impl`, `utest`, and `itest` | Verified |

A protocol session idle for more than 5 seconds was closed without an answer: Spring Boot sets
`server.jetty.connection-idle-timeout` (5 s) on every connector of the server, the protocol connector included, over
its own `ddc.gateway.protocol.idle-timeout` (1 h). Found by the renewal test and fixed in this issue (maintainer,
2026-12-14): each protocol session sets its own idle timeout on its endpoint, proven by
`GatewayApplicationIT.keepsAnIdleProtocolSessionOpenPastTheHttpIdleTimeout`.

Keycloak 26 accepted a second use of a rotated refresh token in the test realm, so the tests prove that the gateway
renews with the newest refresh token, not that Keycloak revokes the old one.

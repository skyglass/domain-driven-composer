# GH-62 Refuse Every Failed Protocol Login Alike and End a Disabled Client's Session

**Milestone:** OS-1

## Goal

Make a failed login through the PostgreSQL protocol and through `ddc-jdbc` reveal nothing an attacker could use, and
let an administrator stop a client in Keycloak without a restart: a wrong secret and an unknown client are refused
alike, a token of another audience is refused, and a client disabled in Keycloak loses its session at the next renewal
of its token (from the reference project's protocol logins, adopted for PostgreSQL, maintainer, 2026-12-13).

## Design (proposed, to be confirmed with the maintainer)

* The client-secret login (ADR-61) answers a wrong secret, an unknown client, and a disabled client with the same
  SQLSTATE and message, as PostgreSQL answers a failed password: `28P01`, "password authentication failed for user
  …", like the refused password login of `authorize-clients-with-keycloak-roles-and-postgresql-grants` (`E-DDC-74`);
  today they share `E-DDC-34`, whose text speaks of access tokens (maintainer, 2026-12-14). The reason goes only to
  the gateway's log, with the client ID and no secret.
* A session of a client-secret login renews its token before the expiry (`dom~token-login~1`); when Keycloak refuses
  the renewal because the client is disabled or its secret rotated, the session ends with an error code and a
  mitigation, and no statement runs after the token's expiry.
* The protocol accepts only tokens for the database: a token Keycloak issued for the REST API, without the scope
  `ddc-database`, is refused at login (ADR-164 decides by the scope, not by an audience;
  `req~log-in-with-an-openid-token~1`). `JavaClientThroughTraefikIT` already proves it
  for `ddc-jdbc`.
* A token issued before its account was disabled stays admitted until it expires; closing that without a Keycloak
  round trip per login is `refuse-a-disabled-accounts-token-before-it-expires` (OS-2).
* **Security:** `affects_authentication_authorization.md`; mitigates account enumeration through login answers and a
  disabled client that keeps its session.

## Dependencies

* `log-in-with-an-openid-token-through-the-postgresql-protocol` (done)
* `log-in-with-ddc-jdbc-through-traefik-and-keycloak-and-reconnect` (done)
* `authorize-clients-with-keycloak-roles-and-postgresql-grants` (done)

## Demo Slice (Rewind Bank)

An operator disables `payments_feed` in Keycloak while it writes; its session ends at the next renewal, and a login
with a wrong secret and one of an unknown client look the same to the client.

## Acceptance Criteria

* A wrong secret, an unknown client, and a disabled client are refused with the answer of a wrong password (`28P01`,
  "password authentication failed for user …"), the same for all three, through the PostgreSQL protocol and through
  `ddc-jdbc`, against the real Keycloak (`Keycloak`, `Slow`).
* An open session of a client disabled in Keycloak ends at its next renewal, with an error code and a mitigation,
  proven by a scenario of `token-login-admitter` and against the real Keycloak with a test client whose token lives
  about 10 seconds; a session of a forwarded token ends at the token's expiry, as before.
* A token Keycloak issued for the REST API, without `ddc-database`, is refused at the protocol login, through the
  PostgreSQL protocol too.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Specify the scenarios in `log-in-with-an-openid-token` (`@pending` first) and their glue with the stand-in
      provider; prove the real Keycloak in `ClientSecretLoginThroughTheGatewayIT` and `TokenLoginThroughTheGatewayIT`.
- [x] Add a client to disable per test (`KeycloakFixture.newClient`, with
      `authorize-clients-with-keycloak-roles-and-postgresql-grants`); give it a short token lifespan for the renewal
      test.
- [x] Update the security assessment of `affects_authentication_authorization.md` (`maintain-security-requirements`).
- [x] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* `req~log-in-with-an-openid-token~1`
* `dom~token-login~1`

## Planning Audit

Overall: PASS

Sources read: AGENTS.md, PLAN.md, ADR-61, ADR-145, ADR-164, ADR-169, `req~log-in-with-an-openid-token~1`
and the scenarios of `token-login-admitter`, the changeset of GH-60, `TokenLoginAdmitterUseCase`,
`JavaClientThroughTraefikIT`, `affects_authentication_authorization.md`.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion names its scenarios or test | |
| trace-targets-exist | REQUIRED | PASS | `req~log-in-with-an-openid-token~1` and `dom~token-login~1` exist | |
| dependencies-done | REQUIRED | PASS | GH-31, the ddc-jdbc login, and GH-60 are completed | |
| open-questions-resolved | REQUIRED | PASS | the answer of a refused client secret and the stale-token limit were decided (maintainer, 2026-12-14) | |
| scope-stays-in-bounds | FLAG | PASS | the stale-token check moved to the OS-2 issue `refuse-a-disabled-accounts-token-before-it-expires` | |
| failure-paths-tested | FLAG | PASS | wrong secret, unknown client, disabled client, refused renewal, REST API token | |
| scales-without-architecture-change | FLAG | PASS | no new state; each instance renews its own sessions | |
| events-stay-the-source-of-truth | FLAG | PASS | no new state; phase 1 | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1 of the build order | |

The backlog is synchronized with the reference project once more at the start of the implementation
(`follow-the-reference-project`).

The synchronization ran on 2026-12-14: the reference project answers every refused login like a wrong password and ends
a disabled client's session at its next check, as this issue does; its other new work (a drop-in driver this project
removed, sharding, applying the log) does not touch it.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| A wrong secret, an unknown client, and a disabled client get the same wrong-password answer, through PostgreSQL and `ddc-jdbc`, against the real Keycloak | scenario `scn~access.token-login-admitter-refuses-every-failed-client-secret-like-a-wrong-password~1` (3 examples, `GatewayCucumberIT`); `ClientSecretLoginThroughTheGatewayIT.refusesAWrongSecretAnUnknownClientAndADisabledClientAlike` and `ClientAuthorizationWithDdcJdbcThroughTraefikIT.refusesAWrongSecretAnUnknownClientAndADisabledClientAlike`: `28P01`, one message with `E-DDC-81` once the client ID is masked; `TokenLoginAdmitterUseCaseTest.answersARefusedClientSecretLikeAWrongPassword` | Verified |
| A disabled client's open session ends at its next renewal with an error code and a mitigation; a forwarded token's session ends at its expiry | scenario `scn~access.token-login-admitter-ends-the-session-of-a-client-disabled-at-its-renewal~1`; `ClientSecretLoginThroughTheGatewayIT.endsTheOpenSessionOfAClientTheAdministratorDisabledAtItsNextRenewal` (real Keycloak, 10 s token, `08` with `E-DDC-36`); `TokenLoginThroughTheGatewayIT.theGatewayEndsTheSessionWhenItsTokenExpires` | Verified |
| A token for the REST API, without `ddc-database`, is refused at the protocol login, through PostgreSQL too | `TokenLoginThroughTheGatewayIT.theDatabaseRefusesATokenWithoutTheScopeAndAnUnmappedSubject` (PostgreSQL protocol, real Keycloak); `JavaClientThroughTraefikIT.aWrongSecretAnExpiredTokenAndATokenWithoutTheDatabaseScopeAreRefusedWithWhatToDo` (`ddc-jdbc`) | Verified |
| The demo slice's documents exist and are traced | user guide `log-in-with-an-openid-token.md` (refusal table row `E-DDC-81`, scope mapping of `ddc-gateway-client`); the two scenarios trace to `req~log-in-with-an-openid-token~1` and `uc~access.token-login-admitter~1` | Verified |

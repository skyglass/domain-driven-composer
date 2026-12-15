# GH-60 Authorize Clients with Keycloak Roles and PostgreSQL Grants

**Milestone:** OS-1

## Goal

PostgreSQL authorizes and the DBA grants; Keycloak admits. A client reaches PostgreSQL only while its Keycloak account is
enabled and holds the role `sgc-gateway-client`, and once connected, only its own role's grants decide what it may do.
The gateway has no data rights of its own and acts for no one (`constr~gateway-acts-for-no-one~1`).

## Design

* **Admission, a gate that can only refuse:** a token login is checked from the token's realm roles at login and at
  every renewal; a password login is checked before it is relayed, by its Keycloak account of the same name, looked up
  through the `sgc-gateway-admission` service account (`view-users` only). A password session has no token to renew,
  so each instance checks the accounts of its own open password sessions every
  `sgc.gateway.protocol.admission-interval` (5 min), an instance job, not a leader-only one: only the instance that
  holds a session can end it (maintainer, 2026-12-14). When Keycloak cannot be asked, a new password login is refused
  (`E-SGC-75`, fail closed) and open sessions stay open (`W-SGC-77`). A refused
  client gets the answer of a wrong password, without saying why. `sgc.gateway.protocol.admission` is `role` (default)
  or `none`, named in readiness.
* **Grants, PostgreSQL alone:** each client is a role the DBA creates with the grants it needs and maps to the client's
  subject; Keycloak's client roles (`schema-owner/writer/reader/admin:<schema>`) describe registration and the
  administration API, never a right on data.
* **No snapshot on the synchronous path:** every synchronous statement runs as the client's role, and PostgreSQL decides.
  The grant snapshot that an asynchronous write needs at intake comes with
  `buffer-asynchronous-writes-of-a-schema-in-the-gateway` (ADR-146).
* **Statement policies:** what exists only in the gateway (the statement categories a client may submit on a schema)
  is the gateway's, and denies by default; they come with the configuration events of
  `keep-the-gateways-configuration-as-events-in-a-configuration-database` (ADR-147).
* **One requirement, rewritten to ADR-145:** the scenarios are those of `req~client-authorization~1` (copied from the
  reference project), rewritten so that the gateway admits by the Keycloak role and PostgreSQL alone checks the grants
  of a synchronous statement: `client-authorizer` and `repeated-refusal-alerter` belong to this issue;
  `grant-snapshot-refresher` and `read-query-authorizer` to `buffer-asynchronous-writes-of-a-schema-in-the-gateway`
  (ADR-146), and `statement-policy-evaluator` to
  `keep-the-gateways-configuration-as-events-in-a-configuration-database` (ADR-147). No second requirement
  `req~authorize-clients-with-two-keys~1` is added.
* **Decision:** ADR-145, promoted to `draft`.
* **Through the identity provider plugin:** the account lookup of admission is a port of `sgc-identity-spi` that the
  Keycloak plugin implements (ADR-61), so the generic provider of `accept-any-openid-connect-provider` can implement it
  too; the check at each token renewal hooks into the renewal of `TokenLoginAdmitterUseCase`, and a refusal ends the
  session as a refused renewal does (`E-SGC-36`, P2, maintainer, 2026-12-10).

## Dependencies

* `log-in-with-an-openid-token-through-the-postgresql-protocol`
* `run-scheduled-jobs-on-the-leader-only`

## Demo Slice (Rewind Bank)

`statement-worker` reads `accounts` and is refused a write by PostgreSQL; Ada disables `payments-feed` in Keycloak and
its open session ends within the admission interval.

## Acceptance Criteria

* The scenarios of `client-authorizer` and `repeated-refusal-alerter` (`req~client-authorization~1`, rewritten to
  ADR-145) pass against the real Keycloak and PostgreSQL (`Keycloak`,
  `Slow`): a client without the role refused at login, a token of a client that Keycloak disabled refused at login,
  also with `sgc-jdbc` through Traefik (moved from `log-in-with-sgc-jdbc-through-traefik-and-keycloak-and-reconnect`,
  maintainer, 2026-12-11), a disabled client's token and password sessions ended, a write
  without a grant refused by PostgreSQL with its own answer, and `admission=none`.
* Each instance checks the accounts of its own open password sessions, and a repeated check changes nothing
  (maintainer, 2026-12-14: the sweep runs on each instance, not on the leader only).
* ADR-145 is `draft` with `Needs` and a test traced to it.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Specify the requirement and its scenarios (`@pending` first).
- [x] Write the admission check at login, at renewal, and as the sweep of each instance.
- [x] Promote ADR-145 to `draft`.
- [x] Add `AuthorizationHotPathArchitectureTest`: the classes that admit a client by its Keycloak roles and the
      gateway's statement policies reach no database connection, so an admission never waits for PostgreSQL;
      PostgreSQL's own grant check stays with PostgreSQL (ADR-145, maintainer, 2026-12-07).
- [x] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Contract

* **Precondition:** a client logs in through the gateway with a token, a client secret, or a database password.
* **Postcondition:** with `admission=role`, the login reaches PostgreSQL only while the client's account is enabled and
  holds `sgc-gateway-client`; otherwise it gets the answer of a wrong password. With `admission=none`, every login
  PostgreSQL accepts is admitted.
* **Invariants:** admission can only refuse, never grant; the answer never says why; PostgreSQL's grants decide every
  statement.
* **Transitions:** an admitted password session is open until it closes or the check of its instance finds its account
  disabled, removed, or without the role, which ends it with `E-SGC-76`; a client-secret session's renewal without the
  role ends it with `E-SGC-80`.
* **Interruption:** Keycloak cannot be asked: a new password login is refused (`E-SGC-75`), open sessions stay open,
  and the next check decides; an instance that stops ends its own sessions with it, so no other instance needs them.

## Trace Targets

* req~client-authorization~1
* dsn~postgresql-authorizes-keycloak-admits~1

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The scenarios pass against the real Keycloak and PostgreSQL | the 10 scenarios of `client-authorizer` and `repeated-refusal-alerter` (`GatewayCucumberIT`); `ClientAuthorizationThroughTheGatewayIT` (password login without the role refused as `28P01`, a token without the role refused, a write without a grant refused by PostgreSQL with `42501`, a disabled account's open password session ended with `E-SGC-76`) `ClientAdmissionOffThroughTheGatewayIT` (`admission=none`), and `ClientAuthorizationWithSgcJdbcThroughTraefikIT` (`sgc-jdbc` through Traefik: a password and a token of an account without the role refused; a client the administrator disabled refused at its next login, as a still-valid token lives until its expiry by ADR-145), `Keycloak`, `Slow` | Verified |
| Each instance checks its own sessions; a repeated check changes nothing | `PasswordSessionAdmissionJobTest` (an instance job), `ClientAuthorizerUseCaseTest`, scenario `checking again ends nothing more` | Verified |
| ADR-145 is `draft` with `Needs` and a test traced to it | `Needs: impl, utest, itest`; `[utest ->]` and `[itest ->]` tags in the tests above and `AuthorizationHotPathArchitectureTest`; the trace check | Verified |
| The demo slice's documents exist and are traced | the user guide's "Who may log in" section; a disabled account's session ended (`ClientAuthorizationThroughTheGatewayIT`); a write refused by PostgreSQL | Verified |

## Planning Audit

Overall: PASS

Sources read: AGENTS.md, PLAN.md, ADR-145, ADR-146, ADR-147, ADR-196, `req~client-authorization~1` and its scenarios,
the changesets of GH-31 and GH-58, the reference project's client authorization.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion names its scenarios or test | |
| trace-targets-exist | REQUIRED | PASS | `req~client-authorization~1` exists; `dsn~postgresql-authorizes-keycloak-admits~1` is ADR-145 | |
| dependencies-done | REQUIRED | PASS | GH-31 and GH-58 are completed | |
| open-questions-resolved | REQUIRED | PASS | the duplicate requirement and the job API were resolved (maintainer, 2026-12-14) | |
| scope-stays-in-bounds | FLAG | PASS | the snapshot and statement-policy use cases moved to 014.7 and 011 | |
| failure-paths-tested | FLAG | PASS | Keycloak down, disabled client, missing grant, `admission=none` | |
| scales-without-architecture-change | FLAG | PASS | each instance checks its own sessions and logins; nothing is shared between instances | |
| events-stay-the-source-of-truth | FLAG | PASS | no new state; phase 1 keeps plain configuration tables | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1 of the build order | |

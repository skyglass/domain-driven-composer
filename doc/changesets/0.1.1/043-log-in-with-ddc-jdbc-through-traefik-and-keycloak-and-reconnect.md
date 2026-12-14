# GH-43 Log In with ddc-jdbc Through Traefik and Keycloak, and Reconnect

**Milestone:** OS-1

## Goal

`ddc-jdbc` logs in as in production: through Traefik, with TLS and the real Keycloak of the test realm, renews its
token before it expires, and connects again after a dropped connection, to another host when one drains or is full, as
PostgreSQL's driver does. Sliced from `connect-with-the-jdbc-driver` on 2026-12-10, as the reference project sliced its
driver, so that the driver and its benchmark come first.

## Design (proposed, to be confirmed with the maintainer)

* **Failover and reconnect, only between statements (ADR-195, G3):** the hosts of `jdbc:ddc://host1,host2:443/...` are
  tried in turn; behind Traefik the URL names one address, and the driver connects to it again, so that Traefik's
  health check sends it to another instance (ADR-133, G2). The driver reconnects without an error to the application
  only before it sends the next statement and outside a transaction. A statement already sent when the connection
  dropped is never sent again: it fails with SQLSTATE `08006` and a mitigation to check its effect and retry, and a
  transaction in progress fails, so the application retries it.
* **Drain and full (P2, maintainer, 2026-12-10):** an instance that drains (`E-DDC-42`) or is full (`E-DDC-41`) makes the
  driver reconnect, with the same rule.
* **Failover is this issue's (G1):** the scenario `scn~statement-intake.jdbc-driver-fails-over-to-another-gateway-instance~1`,
  left `@pending` by `connect-with-the-jdbc-driver`, loses `@pending` here.
* **Token renewal (G4):** when the gateway ends a session because its token expired
  (`dsn~gateway-ends-token-sessions~1`), the driver reconnects between statements with a fresh token from its token
  supplier; a fixed `accessToken` cannot be renewed, so its expiry is an `E-JDBC` error whose mitigation names a token
  supplier or a client-secret login, whose tokens the gateway renews (ADR-61); no secret is logged (ADR-136).
* **Refused logins through Traefik (G5, after the reference project):** a wrong password, an expired token, and an account
  without the database scope `ddc-database` are refused with a message that says what to do. A disabled client needs
  the gateway to ask Keycloak again, which is the admission of `authorize-clients-with-keycloak-roles-and-postgresql-grants`
  (maintainer, 2026-12-11).
* **Two instances behind one Traefik:** Traefik's TCP health check takes an instance that stopped or drains out of
  rotation (ADR-133), so the driver's reconnect to the same address reaches a running one; the second instance runs in
  a JVM of its own, started by the shared test class `GatewayProcess` (maintainer, 2026-12-11).
* **Through Traefik:** the test runs the benchmarked deployment: Traefik, HTTP/2, and Jetty, with the real Keycloak.
* **Security:** `affects_authentication_authorization.md`; no new threat.

## Dependencies

* `connect-with-the-jdbc-driver`
* `benchmark-ddc-jdbc-against-postgresqls-driver-with-rewind-bank-data`

## Demo Slice (Rewind Bank)

`bank-app` keeps working while one gateway instance drains, and Ben's session survives a token renewal.

## Acceptance Criteria

* `JavaClientThroughTraefikIT` (`ReverseProxy`, `Slow`): the driver logs in through Traefik with a Keycloak token,
  reconnects with a fresh token from its supplier after the gateway ended its expired session, and reconnects after
  its connection is dropped; between statements and outside a transaction the application sees no error.
* A statement in flight when the connection drops is not sent again: it fails with SQLSTATE `08006` and a mitigation,
  and no row is written twice (ADR-195).
* An instance that drains or is full makes the driver reconnect: to the next host of a URL with several hosts, and to
  the same address with two instances behind one Traefik; inside a transaction the application gets the error and
  retries.
* A fixed access token that expired is reported with an `E-JDBC` error that names a token supplier or a client-secret
  login.
* Through Traefik, a wrong password, an expired token, and an account without the `ddc-database` scope are refused
  with a message that says what to do.
* The scenarios of `req~connect-with-the-jdbc-driver~1` for failover, reconnect, and a renewed token pass.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Specify the scenarios of failover (several hosts, and one Traefik address), reconnect, an in-flight statement, a
  renewed and a fixed token, and the refused logins (`@pending` first); remove `@pending` from the failover scenario.
- [x] Promote ADR-195 to `draft` with its evidence.
- [x] Write the failover, the reconnect, and the token manager.
- [x] Write `JavaClientThroughTraefikIT`.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| Login through Traefik with a Keycloak token, a fresh token after the expired session, reconnect after a drop | `JavaClientThroughTraefikIT` (`theDriverLogsInThroughTraefikWithATokenAndAClientSecret`, `theDriverReconnectsWithAFreshTokenFromItsSupplierAfterTheGatewayEndedItsExpiredSession`, the drain and crash tests), 5 of 5 green; `[itest -> dsn~jdbc-driver-reconnects-only-between-statements~1]` | Verified |
| A statement in flight is not sent again, `08006` with a mitigation, no row twice | scenario `jdbc-driver-never-sends-a-statement-again-after-its-connection-dropped~1` in `GatewayCucumberIT`; `GatewaySessionTest.neverSendsAStatementAgainThatWasLostAfterItWasSent` | Verified |
| A draining or full instance: the next host of the URL, the same address behind Traefik; a transaction gets the error | scenarios `jdbc-driver-fails-over-to-another-gateway-instance~1` and `jdbc-driver-reconnects-to-the-same-address-when-an-instance-drains~1`; `GatewaySessionTest.triesTheNextHostWhenAnInstanceIsFull`, `reportsALostTransactionOnceAndThenConnectsAgainWithTheSessionsAttributes`; the drain test of `JavaClientThroughTraefikIT` with two instances | Verified |
| A fixed token that expired names a token supplier or a client-secret login | scenario `jdbc-driver-reports-that-a-fixed-token-expired~1` (`E-JDBC-31`); `GatewaySessionTest.explainsThatAFixedTokenCannotBeRenewed` | Verified |
| A wrong password, an expired token, and an account without `ddc-database` refused with what to do | `JavaClientThroughTraefikIT.aWrongSecretAnExpiredTokenAndATokenWithoutTheDatabaseScopeAreRefusedWithWhatToDo` (`E-DDC-57` for the scope); `NeutralProtocolSessionServerUseCaseTest.reportsADatabaseRefusalToTheTokenAdmissionAndRefuses` | Verified |
| The scenarios of failover, reconnect, and a renewed token pass | `GatewayCucumberIT` on `jdbc-driver/scenarios.feature`: 14 of 14 green, none `@pending` | Verified |
| The demo slice: `bank-app` keeps working while an instance drains, and a session survives a token renewal | the drain scenario and test above; scenario `jdbc-driver-reconnects-with-a-fresh-token-from-its-supplier~1`; the user guide's "When a connection drops" | Verified |

## Trace Targets

* req~connect-with-the-jdbc-driver~1
* dsn~jdbc-driver-over-the-gateway-protocol~1
* dsn~jdbc-driver-reconnects-only-between-statements~1 (ADR-195)
* scn~statement-intake.jdbc-driver-fails-over-to-another-gateway-instance~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, `doc/developer_guide.md` ("Workflow handoff", "Which checks to run when"),
`doc/design/architecture_decisions.md` (ADR-61, ADR-115 to ADR-118, ADR-133, ADR-136, ADR-153, ADR-195),
`doc/design/open_issues.md` (none), `doc/changesets/0.1.1/039-connect-with-the-jdbc-driver.md`,
`doc/changesets/0.1.1/041-benchmark-ddc-jdbc-against-postgresqls-driver-with-rewind-bank-data.md`, the feature of
`connect-with-the-jdbc-driver`, `ConnectionSettings` (hosts, token supplier), `ProtocolSessions` (`E-DDC-41`, `E-DDC-42`),
`JavaClientWritesWithItsOwnLoginIT`, the reference project's slice of its driver through Traefik and Keycloak.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion names its test or scenario; the scenarios cover `req~connect-with-the-jdbc-driver~1`, and ADR-195 is promoted with its evidence | |
| trace-targets-exist | REQUIRED | PASS | `req~connect-with-the-jdbc-driver~1`, `dsn~jdbc-driver-over-the-gateway-protocol~1`, `dsn~jdbc-driver-reconnects-only-between-statements~1` (proposed), and the failover scenario exist | |
| dependencies-done | REQUIRED | PASS | GH-39 and GH-41 are merged | |
| open-questions-resolved | REQUIRED | PASS | the gap review's G1 to G5 are confirmed (maintainer, 2026-12-11) and recorded in `resolved_issues.md` | |
| scope-stays-in-bounds | FLAG | PASS | DBeaver and CloudBeaver stay with `use-dbeaver-and-cloudbeaver-with-ddc-jdbc`; speed stays with `013.1.4` | |
| failure-paths-tested | FLAG | PASS | a dropped connection, an in-flight statement, a drain, a full instance, an expired token, and four refused logins each have a criterion | |
| scales-without-architecture-change | FLAG | PASS | reconnecting through Traefik relies on its health check over several instances (ADR-133, ADR-52); the driver keeps no state an instance needs | |
| events-stay-the-source-of-truth | FLAG | PASS | no state is added | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1: no aggregate state; the driver is the gateway's own client | |

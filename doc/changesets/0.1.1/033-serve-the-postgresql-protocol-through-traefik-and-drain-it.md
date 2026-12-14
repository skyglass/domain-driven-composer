# GH-33 Serve the PostgreSQL Protocol Through Traefik and Drain It

**Milestone:** OS-1

## Goal

Run the gateway's PostgreSQL protocol in production as it runs in the tests: through Traefik with TLS passed through,
with a bounded number of sessions, a readiness drain that lets connection pools move to another instance, counters an
operator can watch, and token logins that need no channel binding.

## Design (proposed, to be confirmed with the maintainer)

* Split from `pass-postgresql-statements-through-with-the-clients-own-login` (G5, maintainer, 2026-12-09), as the
  reference project's pass-through slice kept its entry point apart.
* Traefik reaches the protocol connector through its own TCP entry point with TLS passed through (ADR-181), with
  `SSLRequest` and with direct TLS.
* The protocol connector, a connector of the instance's Jetty server with its own virtual-thread pool (ADR-57), takes
  at most `ddc.gateway.protocol.max-sessions` (10,000) sessions per instance, apart from Jetty's request limit, so idle
  JDBC pool connections never block readiness. One more session is refused with PostgreSQL's `53300` and an error code
  whose mitigation names more instances and `ddc.gateway.protocol.max-sessions`; the user guide sets the default against
  PostgreSQL's `max_connections` (100 by default), since each session holds one database connection (N3,
  maintainer, 2026-12-10).
* During the readiness drain the connector stops accepting new connections, so Traefik's TCP probe fails; idle
  sessions end at once with `57P01` and an error code, so a JDBC pool reconnects to another instance, and a session in a
  transaction gets until `ddc.gateway.protocol.drain-timeout` (N4, maintainer, 2026-12-10).
* The requirement is `req~bound-and-drain-protocol-sessions~1` with its use case `protocol-session-keeper`;
  `ddc.gateway.protocol.drain-timeout` is 20 s, so the 10 s readiness drain and the drain fit Kubernetes' default 30 s
  grace period; `ddc.gateway.protocol.max-sessions` stays 10,000, and the user guide sizes it with PostgreSQL's
  `max_connections` (maintainer, 2026-12-10).
* Counters show open protocol sessions, logins by kind and outcome, and sessions refused by the limit (N5, maintainer,
  2026-12-10, as the reference project's protocol slice).
* A key store rotated in Vault, and readiness naming a stale certificate, belong to
  `rotate-secrets-and-keys-without-a-restart` (N2, maintainer, 2026-12-10).
* In `gateway` mode, where the gateway presents its own certificate, the JDBC driver and `psql` log in with
  `channel_binding=disable`; a default login is refused with an error code whose mitigation names
  `channel_binding=disable` and token logins (ADR-161, G6).
* **Security:** `availability_and_failure_handling.md` and `affects_infrastructure_or_configuration.md`; the threats
  of session exhaustion and of a stale certificate.

## Dependencies

* `pass-postgresql-statements-through-with-the-clients-own-login`
* `log-in-with-an-openid-token-through-the-postgresql-protocol`

## Demo Slice (Rewind Bank)

`@component`: Rewind Bank's tellers log in through Traefik with their tokens, and a rolling restart of the gateway
finishes their open sessions.

## Acceptance Criteria

* `ProtocolThroughTraefikIT` (`Slow`): a JDBC client and `psql` work through Traefik's TCP entry point with TLS passed
  through, with `SSLRequest` and with direct TLS, with each login kind of
  `log-in-with-an-openid-token-through-the-postgresql-protocol` on the real Keycloak; readiness still answers over
  HTTP while the session limit is reached, and one more session is refused with `53300` and its error code; a draining
  instance refuses new protocol connections, ends idle sessions at once with `57P01`, and lets a session in a
  transaction finish within `ddc.gateway.protocol.drain-timeout`.
* Counters show open protocol sessions, logins by kind and outcome, and sessions refused by the limit.
* ADR-181 is `draft` with its evidence.
* In `gateway` mode, the JDBC driver and `psql` log in with `channel_binding=disable`, and a default login is refused
  with its error code and mitigation.
* The demo slice works at its test level, and its scenarios are no longer `@pending`.

## Tasks

- [x] Write the Traefik TCP entry point, the session limit, and the drain; prove them with `ProtocolThroughTraefikIT`.
- [x] Write the `gateway` channel-binding mode and the protocol counters.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* dsn~postgresql-protocol-entry-point~1
* dsn~database-certificate-at-the-gateway~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this issue, `doc/changesets/0.1.1/027-pass-postgresql-statements-through-with-the-clients-own-login.md`,
`doc/changesets/0.1.1/031-log-in-with-an-openid-token-through-the-postgresql-protocol.md`,
`doc/backlog/001.7-rotate-secrets-and-keys-without-a-restart.md`, `doc/design/architecture_decisions.md` (ADR-57,
ADR-133, ADR-161, ADR-181), and the reference project's protocol slice and its readiness-drain issues.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | the TCP entry point, the limit, and the drain trace to ADR-181 (N1, confirmed 2026-12-10) | |
| trace-targets-exist | REQUIRED | PASS | ADR-181 and ADR-161 exist | |
| dependencies-done | REQUIRED | PASS | GH-27 and GH-31 are completed changesets | |
| open-questions-resolved | REQUIRED | PASS | N1 to N5 confirmed on 2026-12-10 | |
| scope-stays-in-bounds | FLAG | PASS | the key store's rotation moved to its owner, `rotate-secrets-and-keys-without-a-restart` (N2) | |
| failure-paths-tested | FLAG | PASS | the session limit's refusal and the drain's end have criteria with error codes (N3, N4) | |
| scales-without-architecture-change | FLAG | PASS | the limit and the drain are per instance; Traefik spreads sessions over instances | |
| events-stay-the-source-of-truth | FLAG | PASS | phase 1 of the build order: no aggregate state | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1 of the build order | |

Product review: PASS - an operator restarts the gateway behind Traefik and no teller loses work; signal: the protocol
counters and readiness (N5).

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| `ProtocolThroughTraefikIT` (`Slow`): JDBC and `psql` through Traefik's TCP entry point with TLS passed through, with `SSLRequest` and direct TLS, each login kind on the real Keycloak; readiness answers while the limit is reached and one more session gets `53300`; a draining instance refuses new connections, ends idle sessions with `57P01`, and lets a transaction finish | `ProtocolThroughTraefikIT` (`ReverseProxy`, `Slow`, 7 tests, 0 failures, 35 s): password and token logins with the JDBC driver and `psql`, each with `sslNegotiation`/`sslnegotiation` `postgres` and `direct`; `oneSessionMoreThanTheLimitIsRefusedWhileReadinessStillAnswers` (`53300`, `E-DDC-41`, readiness 200); `aDrainEndsIdleSessionsAtOnceAndLetsATransactionFinish` (`E-DDC-42` on the idle session, a new connection refused, the transaction commits within the 4 s drain timeout); the client-secret login through Traefik in `ClientSecretLoginThroughTheGatewayIT.aClientLogsInWithItsSecretThroughTraefik` (2 tests, 0 failures); `[itest -> dsn~postgresql-protocol-entry-point~1]` | Verified |
| Counters show open protocol sessions, logins by kind and outcome, and sessions refused by the limit | `MicrometerProtocolSessionCounterTest` and `ProtocolSessionKeeperUseCaseTest` (`ddc.gateway.protocol.sessions.open`, `ddc.gateway.protocol.sessions.refused` with `reason`, `ddc.gateway.protocol.logins` with `kind` and `outcome`); the user guide's meters table | Verified |
| ADR-181 is `draft` with its evidence | `doc/design/architecture_decisions.md`: ADR-181 `Status: draft`, `Needs: impl, utest, itest`; the trace finds no defect | Verified |
| In `gateway` mode, the JDBC driver and `psql` log in with `channel_binding=disable`, and a default login is refused with its error code and mitigation | the gateway's own certificate is the default (ADR-161, ADR-182); `ProtocolThroughTraefikIT.theJdbcDriverLogsInThroughTraefikWithAPasswordAndAToken`, `psqlLogsInThroughTraefikWithAPasswordAndAToken`, and `aPasswordLoginWithTheDriversDefaultChannelBindingIsRefusedWithItsFix` (`E-PG-9`, `channel_binding=disable`); the scenario outline `client-session-opener-refuses-channel-binding-to-the-gateways-own-certificate` (`disable`, `prefer`, `require`) in `GatewayCucumberIT`; `PostgresqlLoginForwarderTest` (3 tests); `W-DDC-45` in `ProtocolConnectorTest`, `W-DDC-46` in `TokenLoginAdmitterUseCaseTest` | Verified |
| The demo slice works at its test level, and its scenarios are no longer `@pending` | tellers log in through Traefik with their tokens and a drain finishes their open sessions: `ProtocolThroughTraefikIT`; the 4 scenarios of `req~bound-and-drain-protocol-sessions~1` and the channel-binding outline run in `GatewayCucumberIT`, none `@pending` | Verified |

Validation: `scripts/local-ci.sh --affected --sonar` passed every step but Sonar (project files, workflow lint, secrets,
the JDK 27 build, verify in 220 s, coverage, Grype); Sonar's 6 issues were fixed together and the recheck of the
developer guide passed: a clean `verify` with 192 gateway, 111, 28, 5, 4, and 2 unit tests in the other modules, and 47
Cucumber scenarios plus 34 domain scenarios, all without a failure; the coverage gate at 92.4% of the 18 changed classes;
Grype without a vulnerability; Sonar with 0 issues, 0 hotspots, and an unchanged maintainability ratchet. Sonar's own
gate condition on new code since the previous version (74.1% against 80%) counts files this issue did not touch, which a
scoped run does not test, and `scripts/sonar-local.sh` reports it without failing.

Security findings (ADR-168): the maintainer confirmed on 2026-12-10 that none of Sonar's six findings of this issue is a
security concern (two duplicated literals, two lambdas, and two locks on a method parameter that could only split a
message to the same client at a session end), so none became a threat; `WholeMessageOutput` fixed the locks. The session
limit now mitigates `thrt~a-client-exhausts-the-gateways-resources~1` (ADR-181), and one client taking every session of
an instance is an open threat owned by `let-the-database-bound-what-a-compromised-gateway-can-do`.

# GH-37 Serve the Gateway's Database-Neutral Protocol over WebSocket

**Milestone:** OS-1

## Goal

Give every client a protocol of the gateway that works the same for any database provider, so one thin driver per
language serves PostgreSQL today and Iceberg tomorrow, as the reference setup serves its database's WebSocket protocol
to its Python and Java clients.

## Design (proposed, to be confirmed with the maintainer)

* **Its own entry point, as the PostgreSQL protocol (G1, after the reference project):** a Traefik TCP entry point of
  its own passes TLS through to a Jetty connector of the gateway, which ends TLS with the gateway's own certificate
  (ADR-161, ADR-181) and serves the WebSocket endpoint `/ws/v1` with JSON messages modelled on the published
  WebSocket protocol of the reference setup's database: `login` (an OpenID token, or a client ID and secret exchanged
  at Keycloak, ADR-58), `execute`, `executeBatch`, `createPreparedStatement`, `executePreparedStatement`, `fetch`
  in chunks with a result-set handle, `closeResultSet`, `cancel`, `getAttributes` and `setAttributes`
  (`autocommit`, `currentSchema`), `commit`, `rollback`, `getMetadata`, and `disconnect`.
* Each session opens one session of the schema's provider with the client's own login (ADR-145); results, column
  types, warnings, and errors are the provider's, mapped to the protocol's neutral types; nothing is re-encoded beyond
  that mapping.
* Fetches are pulled by the client, so a slow client slows only its own session; each session runs on a virtual thread
  (ADR-75), with `ddc.gateway.ws.max-message-size` and `ddc.gateway.ws.idle-timeout`.
* **One session limit and one drain for both protocols (P1, maintainer, 2026-12-10):** each WebSocket session leases
  from the session keeper of `serve-the-postgresql-protocol-through-traefik-and-drain-it`, so
  `ddc.gateway.protocol.max-sessions` bounds an instance's sessions of both protocols together, each of which holds one
  database connection; one more session is refused with the provider's answer to too many connections and `E-DDC-41`;
  a draining instance takes no new WebSocket session, ends idle ones at once with `E-DDC-42`, lets one in a transaction
  finish within `ddc.gateway.protocol.drain-timeout`, and the protocol meters count them (ADR-181).
* The admission of `authorize-clients-with-keycloak-roles-and-postgresql-grants` applies to these sessions once that
  issue is done.
* The protocol is documented in `doc/api/websocket-protocol-v1.md`, checked against the code, so a Python or Go client
  can follow; a Python DB-API client is a later issue, on the maintainer's confirmation.
* **Protocol version and client details at login (G3, after the reference project, whose gateway forwards its
  driver's protocol version and attributes):** `login` carries `protocolVersion`, `clientName`, `clientVersion`, and
  `driverName`; an unknown version is refused with an error code and a mitigation naming the versions served; the
  client details go into the session's log entry and its metrics, so an operator sees which drivers connect.
* **Meters per protocol (G5):** the session and login meters of ADR-181 carry `protocol=postgresql` or
  `protocol=websocket`.
* **Decision:** ADR-152 (`proposed`); ADR-185 (`proposed`).
* **Security (G2):** `impacts_external_interfaces_apis.md`: `thrt~a-web-page-opens-the-gateways-websocket~1`, mitigated
  by ADR-185 (the handshake refuses browser origins unless allowed, `login` first, a message size limit);
  `affects_authentication_authorization.md`: the token login of GH-31, unchanged.
* **One token login:** a token login and a client-secret login reuse the token login admitter of
  `log-in-with-an-openid-token-through-the-postgresql-protocol`, with its refusals and session end (`E-DDC-34`, `E-DDC-35`,
  `E-DDC-36`), instead of a second implementation (P3, maintainer, 2026-12-10).

## Dependencies

* `define-a-pluggable-database-provider-spi`
* `read-every-secret-through-secret-references-from-vault` (error codes, ADR-48)
* `serve-the-postgresql-protocol-through-traefik-and-drain-it` (the session keeper, the drain, and the meters, G4)
* `log-in-with-an-openid-token-through-the-postgresql-protocol` (the token login admitter, G4)

## Demo Slice (Rewind Bank)

A test client logs in with `bank-app`'s token and reads an account through `/ws/v1`, as the role `bank_app`.

## Acceptance Criteria

* The scenarios of `req~serve-a-database-neutral-protocol~1` pass in `GatewayCucumberIT` on the shared PostgreSQL with
  the test identity provider, so the pull-request check runs them (G5): each message, a token login, a client-secret
  login, a refused login, an unknown protocol version, a large result fetched in chunks, a cancel, and a dropped
  connection.
* `WebSocketProtocolThroughTraefikIT` (`ReverseProxy`, `Slow`): a client logs in through Traefik's own entry point with
  TLS passed through and a real Keycloak token, and runs a query as its own role (G1).
* A handshake with a browser `Origin` that is not allowed, a first message other than `login`, and a message above the
  size limit are refused with an error code; ADR-185 is `draft` with its test (G2).
* The session and login meters carry the protocol, and the session's log entry names the client and driver (G3, G5).
* The protocol document equals the messages the code accepts.
* ADR-152 is `draft` with `Needs` and a test traced to it.
* A session whose token expires, or whose renewal is refused, ends with a protocol message that carries `E-DDC-35` or
  `E-DDC-36`.
* WebSocket sessions share the session limit and the drain of the PostgreSQL protocol: one session above the limit is
  refused with `E-DDC-41`, and a drain ends an idle session at once with `E-DDC-42` and lets a transaction commit.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Specify the requirement and its scenarios (`@pending` first).
- [x] Write the WebSocket endpoint, the messages, and their mapping onto the provider SPI.
- [x] Write the protocol document and its check.
- [x] Promote ADR-152 and ADR-185 to `draft`.
- [x] Add the Traefik entry point and the Jetty connector of the protocol.
- [x] Write `WebSocketProtocolThroughTraefikIT`.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The scenarios of `req~serve-a-database-neutral-protocol~1` pass in `GatewayCucumberIT` | `GatewayCucumberIT` with the requirement's features: 17 scenarios, 0 failures, 2026-12-10 22:31; each message, token and client-secret login, refused login, unknown version, chunked fetch, cancel, and dropped connection (`scn~statement-intake.neutral-protocol-session-server-...~1`, `[at ->]` tags in `NeutralProtocolSessionServerUseCaseAcceptanceTest`); the trace passes | Verified |
| `WebSocketProtocolThroughTraefikIT` logs in through Traefik with a real Keycloak token and queries as its own role | `WebSocketProtocolThroughTraefikIT` (`ReverseProxy`, `Slow`): 3 tests, 0 failures, 2026-12-10 22:34, on Traefik's own entry point with TLS passed through and a real Keycloak token; `current_user` is the client's role | Verified |
| A browser origin, a first message other than `login`, and an oversized message are refused with an error code; ADR-185 is `draft` with its test | scenarios `scn~statement-intake.neutral-protocol-session-server-refuses-a-browser-origin~1`, `scn~statement-intake.neutral-protocol-session-server-refuses-a-statement-before-the-login~1`, `scn~statement-intake.neutral-protocol-session-server-ends-a-session-on-an-oversized-message~1` (E-DDC-50, E-DDC-52, E-DDC-53); `NeutralProtocolAdmissionDomainAcceptanceTest` and `WebSocketConnectorTest` (`[utest -> dsn~websocket-handshake-refuses-browser-origins~1]`); ADR-185 `draft`, `Needs: impl, utest, itest` | Verified |
| The session and login meters carry the protocol, and the log entry names the client and driver | `MicrometerProtocolSessionCounterTest.countsOpenAndRefusedSessionsAndLoginsByKindAndOutcome`, `ProtocolSessionKeeperUseCaseTest.countsTheSessionsOfEachProtocolAgainstOneLimit`, `NeutralProtocolSessionServerUseCaseTest.opensAPasswordSessionAndLogsTheClient` | Verified |
| The protocol document equals the messages the code accepts | `NeutralMessagesTest.theProtocolDocumentListsExactlyTheCommandsTheCodeAccepts` against `doc/api/websocket-protocol-v1.md` | Verified |
| ADR-152 is `draft` with `Needs` and a test traced to it | ADR-152 `draft`; `[utest ->]` in `NeutralMessagesTest` and `NeutralProtocolAdmissionDomainAcceptanceTest`, `[itest ->]` in `WebSocketProtocolThroughTraefikIT`; the trace passes | Verified |
| A session whose token expires or whose renewal is refused ends with `E-DDC-35` or `E-DDC-36` | scenario `scn~statement-intake.neutral-protocol-session-server-ends-a-session-when-its-token-expires~1` (E-DDC-35); the refused renewal shares the token's session end: `TokenLoginAdmitterUseCaseTest.endsTheSessionWithItsErrorWhenARenewalIsRefused` (E-DDC-36) and `NeutralSessionTest.endsWhenTheLeaseOrTheTokenEnds` | Verified |
| WebSocket sessions share the session limit and the drain: `E-DDC-41` above the limit, `E-DDC-42` for an idle session, a transaction commits | scenarios `scn~statement-intake.neutral-protocol-session-server-shares-the-session-limit~1` and `scn~statement-intake.neutral-protocol-session-server-drains-its-sessions~1`; `WebSocketConnectorTest.endsATokenSessionWhenItsTokenExpiresAndAnIdleSessionWhenTheInstanceDrains` | Verified |
| The demo slice's documents or generated artifacts exist and are traced | `WebSocketProtocolThroughTraefikIT`: `bank-app`'s token reads `granted` as `bank_app` and is refused `withheld` with 42501 | Verified |

Checks, 2026-12-10: the recheck of the developer guide (`clean verify` with the scoped unit tests, 597 run, `GatewayApplicationIT` 5, `AutocommitCursorReadIT` 2), the coverage gate (91.8% of 24 changed classes), Grype (no vulnerabilities), Sonar (0 issues, 0 hotspots, quality gate passed). The acceptance tests were written after the first code, not red first. Added on the quality goal review (maintainer, 2026-12-10, "confirm all in OS-1"): ADR-186 (a fast client is slowed down by its waiting bytes, `WebSocketConnectorTest.slowsAClientThatLeavesTooManyMessagesWaitingDownAndAnswersThemAll`) and ADR-187 (autocommit results read with a cursor, `JdbcProviderSessionTest`, `AutocommitCursorReadIT`).

## Trace Targets

* req~serve-a-database-neutral-protocol~1
* dsn~database-neutral-protocol-over-websocket~1
* dsn~websocket-handshake-refuses-browser-origins~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md` (the JDBC driver first, 2026-12-10), this issue,
`doc/changesets/0.1.1/033-serve-the-postgresql-protocol-through-traefik-and-drain-it.md`,
`doc/changesets/0.1.1/035-define-a-pluggable-database-provider-spi.md`, `doc/backlog/013.1-connect-with-the-jdbc-driver.md`,
`doc/design/architecture_decisions.md` (ADR-58, ADR-75, ADR-145, ADR-152, ADR-161, ADR-181, ADR-185),
`doc/design/security/impacts_external_interfaces_apis.md`, and the reference project's changeset that served its
database's WebSocket protocol (its own TCP entry point, TLS passed through to a connector of the gateway) and its
drop-in driver's work (the protocol version and driver attributes forwarded).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | the messages, logins, refusals, and the shared limit and drain are `req~serve-a-database-neutral-protocol~1` with scenarios; transport and handshake trace to ADR-152 and ADR-185 | |
| trace-targets-exist | REQUIRED | PASS | ADR-152 and ADR-185 exist; the requirement is specified first, by the issue's first task | |
| dependencies-done | REQUIRED | PASS | GH-8, GH-31, GH-33, and GH-35 are completed changesets | |
| open-questions-resolved | REQUIRED | PASS | G1 to G5 confirmed by the maintainer on 2026-12-10 ("confirm all") | |
| scope-stays-in-bounds | FLAG | PASS | asynchronous writes over the protocol stay with the 014 issues, the driver's metadata values with `connect-with-the-jdbc-driver` | |
| failure-paths-tested | FLAG | PASS | refused login, unknown version, browser origin, oversized message, cancel, dropped connection, limit, drain, token expiry | |
| scales-without-architecture-change | FLAG | PASS | one virtual thread and one provider session per client session, bounded by the shared session keeper (ADR-75, ADR-181) | |
| events-stay-the-source-of-truth | FLAG | PASS | no stored state of its own; sessions are counted, not kept (phase 1, ADR-77 waits for phase 3) | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1 keeps no aggregate; the protocol is the one `ddc-jdbc` uses, so the gateway's own clients take the same path | |

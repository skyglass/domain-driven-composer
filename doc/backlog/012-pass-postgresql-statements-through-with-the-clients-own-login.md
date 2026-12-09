# Pass PostgreSQL Statements Through with the Client's Own Login

**Milestone:** OS-1

## Goal

Serve the PostgreSQL wire protocol v3 through the plugin, open each session with the client's own login, and pass every statement through unchanged.

## Design (proposed, to be confirmed with the maintainer)

* `WireProtocolServer` and `LoginForwarder` in the SPI; the PostgreSQL plugin relays startup, `SSLRequest`, SCRAM authentication end to end (the gateway never sees a reusable secret), simple and extended query, `COPY`, and `CancelRequest` (ADR-57, ADR-58).
* The gateway's `intake` module accepts connections on virtual threads and uses `ClientSession` for its lifecycle; the reference is the one `ddc-schemas.yml` names for the schema; the gateway keeps no state of its own for a session beyond its connection.
* The generated repositories and any SQL tool work through the gateway unchanged.
* The protocol is served by a protocol connector of the instance's Jetty server, a `ConnectionFactory` on its own port
  (`ddc.gateway.protocol.port`, 5432 by default) that answers `SSLRequest` and direct TLS with the reference database's own certificate and key
  (`ddc.gateway.protocol.keystore`, a PKCS12 key store that names the gateway's host too, read from Vault like its
  password through secret references, ADR-137), so SCRAM channel binding passes through (ADR-161, DB-1); towards
  PostgreSQL it verifies the database's certificate with `verify-full` against `ddc.gateway.protocol.upstream-trust`. Traefik reaches it
  through a TCP entry point with TLS passed through (ADR-133).
* The protocol connector has its own virtual-thread pool and at most `ddc.gateway.protocol.max-sessions` (10,000)
  sessions per instance, apart from Jetty's request limit, so idle JDBC pool connections never block readiness. During
  the readiness drain it stops accepting new connections, so Traefik's TCP probe fails, while open sessions finish.
* **Phase 1 of the build order** (maintainer, 2026-12-09): no dependency on `save-and-load-an-aggregate-with-a-generated-repository`, which come with event sourcing in phase 3; it reads the schema declarations from their plain SQL tables.

## Dependencies

* `declare-each-schemas-configuration-and-route-statements-by-it`
* `probe-which-protocol-postgresql-drivers-speak`
* `read-every-secret-through-secret-references-from-vault`

## Demo Slice (Rewind Bank)

`@component`: `bank-app` saves through the gateway with its own login, with the generated repository of
`save-and-load-an-aggregate-with-a-generated-repository`, which now comes first (maintainer, 2026-12-08).

## Acceptance Criteria

* The scenarios of `statement-forwarder` and `client-session-opener` pass with the PostgreSQL JDBC driver and `psql`.
* `AggregateTransactionIT` passes through the gateway.
* `StatementRoundTripIT` runs the JDBC driver, psycopg, pgx, and `psql` through the gateway with `verify-full` on both
  sides, on the first Testcontainers and Compose setups: simple and prepared statements, batches and pipelines, `COPY`,
  a cancel, and an error each return what a direct connection returns (maintainer, 2026-12-08).
* The gateway refuses a database whose certificate does not match its CA or host name, with an error code and a
  mitigation, and readiness names it; a key store rotated in Vault is used by the next session without a restart
  (ADR-161).
* The JDBC driver and `psql` log in through the gateway with their default `channel_binding` and with
  `channel_binding=require` in `database` mode, and with `channel_binding=disable` in `gateway` mode, where a default
  login is refused with an error code whose mitigation names `channel_binding=disable` and token logins (ADR-161).
* `FreshDatabaseSetup` applies the user guide's database setup as a role without superuser, and the PostgreSQL
  plugin's production code issues no `ALTER SYSTEM` (`constr~managed-postgresql-supported~1`).
* The demo slice works at its test level, and its scenarios are no longer `@pending`.

## Tasks

- [ ] Write the SPI ports and the PostgreSQL relay.
- [ ] Write the user guide's database setup SQL and `FreshDatabaseSetup`, which applies exactly those blocks in the
      integration tests (ADR-35).
- [ ] Write the protocol connector on Jetty; prove with `ProtocolThroughTraefikIT` (`Slow`) that a JDBC client and
      `psql` work through Traefik's TCP entry point with TLS passed through, with `SSLRequest` and with direct TLS;
      that readiness still answers over HTTP while the session limit is reached; and that a draining instance refuses
      new protocol connections and finishes its open sessions.
- [ ] Write `GatewayApplicationIT` (smoke set).
- [ ] Write the user guide's settings for managed PostgreSQL (RDS, Cloud SQL, Azure) beside the database setup, and
      `ManagedPostgresqlArchitectureTest`: no `ALTER SYSTEM` in the plugin's production code.
- [ ] Promote ADR-57, ADR-58, and ADR-161 to `draft`, and `constr~managed-postgresql-supported~1` with ADR-59's evidence.
- [ ] Add `DatabaseLoginTimeoutArchitectureTest`: every connection to PostgreSQL is opened by the one class that sets
      its login timeout, so a login never hangs on an unreachable database (maintainer, 2026-12-07).
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~pass-statements-through-unchanged~1
* req~open-sessions-with-the-clients-own-login~1
* dsn~wire-protocol-through-plugin~1
* dsn~forwarded-client-login~1
* dsn~http2-through-traefik~1
* dsn~database-certificate-at-the-gateway~1

## Planning Audit

Overall: FAIL

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, `doc/changesets/0.1.1/015-probe-which-protocol-postgresql-drivers-speak.md`,
`doc/changesets/0.1.1/017-probe-postgresqls-openid-login.md`, `doc/experiments/driver-protocol.md`,
`doc/experiments/postgresql-openid-login.md`, `doc/design/database_issues.md`, `doc/design/domain/use_cases.md`,
`doc/backlog/007-save-and-load-an-aggregate-with-a-generated-repository.md`,
`doc/changesets/0.1.1/025-declare-each-schemas-configuration-and-route-statements-by-it.md`; the trace targets in
`doc/design/architecture_decisions.md` and `doc/design/domain/statement-intake/requirements/`.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | `AggregateTransactionIT` through the gateway and the demo slice stay here: 007, with the generated repository, now comes first (maintainer, 2026-12-08) | |
| trace-targets-exist | REQUIRED | PASS | all six exist | |
| dependencies-done | REQUIRED | FAIL | `declare-each-schemas-configuration-and-route-statements-by-it` (011.1) is still in the backlog; it comes first (maintainer, 2026-12-08) | passes once 011.1 is completed |
| open-questions-resolved | REQUIRED | PASS | none open in `doc/design/open_issues.md` | |
| scope-stays-in-bounds | FLAG | FLAG | `GatewayApplicationIT` exists already; the task means adding a protocol session to it | this changeset's task wording |
| failure-paths-tested | FLAG | PASS | wrong CA or host name, a default login in `gateway` mode, a cancel, an error | |
| scales-without-architecture-change | FLAG | PASS | sessions on virtual threads with a per-instance limit; no session state beyond the connection | |
| events-stay-the-source-of-truth | FLAG | PASS | no state of the gateway is added | |
| built-as-the-gateways-own-client | FLAG | PASS | no lifecycle is added; `ClientSession` stays a connection's lifecycle | |

# Pass PostgreSQL Statements Through with the Client's Own Login

**Milestone:** OS-1

## Goal

Serve the PostgreSQL wire protocol v3 through the plugin, open each session with the client's own login, route every
statement by its schema's configuration, and pass it through unchanged, so that a client works through the gateway
exactly as with PostgreSQL.

## Design (proposed, to be confirmed with the maintainer)

* `WireProtocolServer` and `LoginForwarder` in the SPI; the PostgreSQL plugin relays startup, `SSLRequest`, SCRAM
  authentication end to end (the gateway never sees a reusable secret), simple and extended query, `COPY`, and
  `CancelRequest` (ADR-57, ADR-58).
* The gateway's `intake` module accepts connections on virtual threads and uses `ClientSession` for its lifecycle; the
  gateway keeps no state of its own for a session beyond its connection.
* **References (G2, maintainer, 2026-12-09):** each reference is a setting, `ddc.gateway.references.<name>.url` (host,
  port, and database of the reference PostgreSQL), verified with `verify-full` against
  `ddc.gateway.protocol.upstream-trust`. A session connects to the reference its startup `database` parameter names,
  otherwise to `ddc.gateway.default-reference`; a statement whose route names another reference is refused with
  `E-GW-21`.
* **The session's schema (G3):** after the login completes, and after every session statement that can change the
  search path (`SET` or `RESET search_path`, `DISCARD ALL`), the gateway asks the database itself with
  `SELECT current_schema()` and consumes that answer before it passes `ReadyForQuery` on; `StatementRouteResolverUseCase`
  routes every simple `Query` and every `Parse` with it.
* **A refused route over the wire (G4):** a PostgreSQL `ErrorResponse` with SQLSTATE `0A000` (feature not supported),
  the message carrying `E-GW-20` or `E-GW-21` and the hint its mitigation; in the extended protocol the gateway then
  discards messages until `Sync`, as PostgreSQL does after an error.
* **TLS:** a protocol connector of the instance's Jetty server, a `ConnectionFactory` on its own port
  (`ddc.gateway.protocol.port`, 5432 by default), answers `SSLRequest` and direct TLS with the reference database's own
  certificate and key (`ddc.gateway.protocol.keystore`, a PKCS12 key store that names the gateway's host too, read from
  Vault through secret references, ADR-137), so SCRAM channel binding passes through in `database` mode (ADR-161, DB-1).
* **No secret in any output (G7):** a statement passed through, and every value it returns, appears in no log line,
  error message, or metric of the gateway; the router logs the route and the schemas only.
* **Phase 1 of the build order** (maintainer, 2026-12-09): no dependency on
  `save-and-load-an-aggregate-with-a-generated-repository`, which comes with event sourcing in phase 3; the schemas'
  configurations come from their plain SQL table.
* **Moved out (G5, G6, maintainer, 2026-12-09):** Traefik's TCP entry point, the session limit and the readiness drain,
  a key store rotated in Vault, and the `gateway` channel-binding mode go to
  `serve-the-postgresql-protocol-through-traefik-and-drain-it`; `FreshDatabaseSetup` and the managed-PostgreSQL
  settings go to `return-database-administration-to-the-dba-with-fixtures`; `AggregateTransactionIT` through the
  gateway goes to `save-and-load-an-aggregate-with-a-generated-repository` (G1).
* **Security:** `impacts_external_interfaces_apis.md`, `affects_authentication_authorization.md`, and
  `introduces_or_modifies_sensitive_data_handling_security_relevant_processing_or_data_access_behavior.md`; the
  threats of a secret in a statement reaching the gateway's output (G7) and of an unverified reference database
  (ADR-161).

## Dependencies

* `declare-each-schemas-configuration-and-route-statements-by-it`
* `probe-which-protocol-postgresql-drivers-speak`
* `read-every-secret-through-secret-references-from-vault`

## Demo Slice (Rewind Bank)

`@integration` (G1, maintainer, 2026-12-09): Rewind Bank's tellers work through the gateway with the JDBC driver and
their own login, in plain SQL: open an account, deposit, and transfer between two accounts in one transaction, on
`accounts` and `transfers` configured `PASS_THROUGH` on `rewind-bank`; the same with the generated repository follows
in `save-and-load-an-aggregate-with-a-generated-repository`.

## Acceptance Criteria

* The scenarios of `statement-forwarder` and `client-session-opener` pass with the PostgreSQL JDBC driver and `psql`.
* `StatementRoundTripIT` runs the JDBC driver, psycopg, pgx, and `psql` through the gateway with `verify-full` on both
  sides: simple and prepared statements, batches and pipelines, `COPY`, a cancel, and an error each return what a
  direct connection returns (maintainer, 2026-12-08).
* **Exactly as with PostgreSQL (G8):** `StatementRoundTripIT` runs one `conformance-corpus.sql` directly and through the
  gateway with every client and finds no difference: types, `NULL`, errors, a syntax error, `SET`, DDL, `CREATE ROLE`,
  writes, `current_user`, and a statement refused by the client's grants; the user guide's page "Works exactly as with
  PostgreSQL" lists every statement kind and driver feature.
* After `SET search_path`, an unqualified statement is routed by the new schema (G3); a write to a `BUFFERED` schema is
  refused with SQLSTATE `0A000` and `E-GW-20`, and the session goes on after `Sync` (G4).
* A session reaches the reference its `database` parameter names, otherwise the default reference (G2).
* **No secret in any output (G7):** a canary as the password of `CREATE ROLE` and `ALTER ROLE`, and as a selected
  value, through the gateway to the real PostgreSQL, is absent from the console, the log, and the metrics.
* The gateway refuses a database whose certificate does not match its CA or host name, with an error code and a
  mitigation (ADR-161).
* The JDBC driver and `psql` log in through the gateway with their default `channel_binding` and with
  `channel_binding=require` in `database` mode (ADR-161).
* The demo slice works at its test level, and its scenarios are no longer `@pending`.

## Tasks

- [ ] Write the SPI ports and the PostgreSQL relay, with the session's schema and the refusal over the wire.
- [ ] Write the protocol connector on Jetty with the reference's certificate, and the references' settings.
- [ ] Write `StatementRoundTripIT` with `conformance-corpus.sql`, and the canary test.
- [ ] Write the user guide's page "Works exactly as with PostgreSQL" and the references' settings.
- [ ] Add a protocol session to `GatewayApplicationIT` (smoke set).
- [ ] Promote ADR-57, ADR-58, and ADR-161 to `draft`.
- [ ] Add `DatabaseLoginTimeoutArchitectureTest`: every connection to PostgreSQL is opened by the one class that sets
      its login timeout, so a login never hangs on an unreachable database (maintainer, 2026-12-07).
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~pass-statements-through-unchanged~1
* req~open-sessions-with-the-clients-own-login~1
* dsn~wire-protocol-through-plugin~1
* dsn~forwarded-client-login~1
* dsn~database-certificate-at-the-gateway~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, `doc/changesets/0.1.1/015-probe-which-protocol-postgresql-drivers-speak.md`,
`doc/changesets/0.1.1/017-probe-postgresqls-openid-login.md`, `doc/experiments/driver-protocol.md`,
`doc/experiments/postgresql-openid-login.md`, `doc/design/database_issues.md`, `doc/design/domain/use_cases.md`,
`doc/backlog/007-save-and-load-an-aggregate-with-a-generated-repository.md`,
`doc/changesets/0.1.1/025-declare-each-schemas-configuration-and-route-statements-by-it.md`, the reference project's
transparent pass-through changeset; the trace targets in `doc/design/architecture_decisions.md` and
`doc/design/domain/statement-intake/requirements/`. Gap review G1 to G8 confirmed (maintainer, 2026-12-09).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion has its scenario or test; `AggregateTransactionIT` through the gateway moved to 007 (G1) | |
| trace-targets-exist | REQUIRED | PASS | all five exist; `dsn~http2-through-traefik~1` moved to 012.5 | |
| dependencies-done | REQUIRED | PASS | 011.1 is GH-25, 012's probe GH-15, the secret references GH-8 | |
| open-questions-resolved | REQUIRED | PASS | none open in `doc/design/open_issues.md` | |
| scope-stays-in-bounds | FLAG | PASS | Traefik, the drain, rotation, and the `gateway` mode moved to 012.5; fixtures and managed PostgreSQL to 013.4 (G5) | |
| failure-paths-tested | FLAG | PASS | wrong CA or host name, a refused route with `0A000`, a cancel, an error, a canary secret | |
| scales-without-architecture-change | FLAG | PASS | sessions on virtual threads; no session state beyond the connection; configuration read per transaction | |
| events-stay-the-source-of-truth | FLAG | PASS | no state of the gateway is added | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1: no lifecycle is added; `ClientSession` stays a connection's lifecycle | |

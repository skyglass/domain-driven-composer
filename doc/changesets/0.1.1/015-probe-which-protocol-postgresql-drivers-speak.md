# GH-15 Probe Which Protocol PostgreSQL Drivers Speak

**Milestone:** OS-1

## Goal

Prove on real drivers what the pass-through must carry, before any relay code depends on it: the PostgreSQL JDBC
driver, psycopg (libpq), pgx, and `psql`, against PostgreSQL 18.

## Design (proposed, to be confirmed with the maintainer)

* For each driver: `SSLRequest` or direct TLS (ALPN `postgresql`), SCRAM with and without channel binding (which ties
  the login to the TLS session and so to the hop where TLS ends), the simple and the extended query protocol,
  pipelining, `COPY`, `CancelRequest` (a new connection with the backend key), and the startup parameters it sends.
* Like the reference setup's study (maintainer, 2026-12-08): each driver against the proxy's self-signed certificate
  with `sslmode=require` and with `verify-full` and a trusted root; a dropped connection and the next statement; six
  idle seconds, for a keep-alive.
* Which driver versions offer OAUTHBEARER and how a token is passed, without a login: PostgreSQL offers OAUTHBEARER
  only with a validator module, which `probe-postgresqls-openid-login` decides and where each offering driver logs in
  with a real token.
* A recording proxy in the test JVM terminates each driver's TLS and records the messages, in three modes: its own
  certificate with TLS to PostgreSQL, its own certificate with plain text to PostgreSQL, and PostgreSQL's own
  certificate with TLS (added from the first results, to decide channel binding). The drivers run in pinned containers
  (`python:3.12-slim` with psycopg 3, `golang:1.25` with pgx v5, `postgres:18` for `psql`), the PostgreSQL JDBC driver
  in the test JVM, and containers reach the proxy on the host through `SharedTestDatabase.exposeHostPorts`; PostgreSQL
  runs in a disposable container with `ssl=on`, because the shared one has no TLS and its settings never change. The results, with each driver's version and the date of the run, go to
  `doc/experiments/driver-protocol.md`, and every surprise to `doc/design/postgresql_database_issues.md`.
* The probe decides what `pass-postgresql-statements-through-with-the-clients-own-login` must build, in particular how
  channel binding works when TLS ends at the gateway.

## Dependencies

* `share-one-postgresql-container-across-test-jvms`

## Demo Slice (Rewind Bank)

None of its own: it decides how `bank-app` (JDBC) and Ben's tools connect.

## Acceptance Criteria

* Each driver's row of the experiment is backed by a recorded run (`DriverProtocolProbeIT`, tagged `Benchmark` and
  `ReverseProxy`, so it runs only on demand, as the reference setup's study does).
* Channel binding through the gateway is decided with the maintainer from the probe's result.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Write the recording proxy and the probe for the four drivers.
- [x] Write the experiment document and the database issues found.
- [x] Run the product discovery review before committing a visible change.
- [x] Run the probe and the trace; record the acceptance evidence.

## Trace Targets

None: a probe proves no implementation. The experiment and its recorded runs inform ADR-57
(`dsn~wire-protocol-through-plugin~1`), which `pass-postgresql-statements-through-with-the-clients-own-login` promotes.

## Planning Audit

Overall: PASS

Sources read: AGENTS.md, PLAN.md, doc/developer_guide.md, ADR-35, ADR-57, ADR-61, ADR-152, ADR-153,
`pass-postgresql-statements-through-with-the-clients-own-login`, `probe-postgresqls-openid-login`,
`serve-the-gateways-database-neutral-protocol-over-websocket`, `SharedTestDatabase`, `TestNetwork`, and the reference
setup's `DriverProtocolStudyIT`, `RecordingTlsProxy`, its probe scripts, and `doc/experiments/driver-protocol.md`; gap
review D1 to D5 (maintainer, 2026-12-08).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | a probe: each criterion is proven by the recorded runs and the experiment document, not by a trace tag (D2) | |
| trace-targets-exist | REQUIRED | PASS | none by design; the experiment cites ADR-57, which exists | |
| dependencies-done | REQUIRED | PASS | GH-11 is complete | |
| open-questions-resolved | REQUIRED | PASS | tags, scope, OAUTHBEARER's owner, and where the drivers run are decided (D1 to D5); channel binding is decided from the result | |
| scope-stays-in-bounds | FLAG | PASS | test code and documents only | |
| failure-paths-tested | FLAG | PASS | refused certificates, a dropped connection, a cancel, and channel binding through a proxy that ends TLS are recorded | |
| scales-without-architecture-change | FLAG | PASS | not affected | |
| events-stay-the-source-of-truth | FLAG | PASS | not affected | |
| built-as-the-gateways-own-client | FLAG | PASS | not affected | |

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| Each driver's row of the experiment is backed by a recorded run (`DriverProtocolProbeIT`, tagged `Benchmark` and `ReverseProxy`) | `DriverProtocolProbeIT.recordsWhatEveryDriverSends` (`Benchmark`, `ReverseProxy`), run locally on 2026-12-08 in 150 s: passed; pgjdbc 42.7.14, psycopg 3.3.9 with libpq 18.6, pgx v5.13.0, `psql` 18.7, each in the modes `tls`, `plain`, and `same-cert`; its results and transcripts are the rows of `doc/experiments/driver-protocol.md`, the surprises DB-1 and DB-2 | Verified |
| Channel binding through the gateway is decided with the maintainer from the probe's result | option (a), confirmed by the maintainer on 2026-12-08: the gateway presents the reference database's own certificate and key, with TLS to PostgreSQL (ADR-161, `proposed`; the experiment's decision; `pass-postgresql-statements-through-with-the-clients-own-login` builds and tests it) | Verified |
| The demo slice's documents or generated artifacts exist and are traced | none of its own; the experiment decides how `bank-app` (JDBC) and Ben's tools connect: unchanged, with their drivers' defaults; ADR-161 is traced (`Covers: constr~database-neutral-core~1`), and the trace found no defects | Verified |

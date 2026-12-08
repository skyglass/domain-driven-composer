# Which Protocol PostgreSQL's Drivers Speak

What the pass-through (`pass-postgresql-statements-through-with-the-clients-own-login`) must carry, measured on real
drivers against PostgreSQL 18 on 2026-12-08 (`probe-which-protocol-postgresql-drivers-speak`). It informs ADR-57
(`dsn~wire-protocol-through-plugin~1`).

## How it was measured

`DriverProtocolProbeIT` (tags `Benchmark` and `ReverseProxy`, about 150 s, run on demand) runs each driver through
`RecordingPostgresqlProxy`, a proxy in the test that stands where the gateway will stand. It accepts an `SSLRequest`
with `S` or a direct TLS handshake (ALPN `postgresql`), terminates the driver's TLS, opens its own connection to
PostgreSQL, and records the plain bytes of both directions; `PostgresqlTranscript` reads them as protocol v3 messages.
PostgreSQL runs in a disposable `postgres:18` container with `ssl=on` and the image's self-signed certificate (issued
for `localhost`), and offers SCRAM-SHA-256 logins. The proxy runs in three modes:

| Mode | Certificate the drivers see | Proxy to PostgreSQL |
|---|---|---|
| `tls` | the proxy's own | TLS |
| `plain` | the proxy's own | plain text |
| `same-cert` | PostgreSQL's own certificate and key | TLS |

| Driver | Version | Runs in |
|---|---|---|
| PostgreSQL JDBC (pgjdbc) | 42.7.14 | the test JVM |
| psycopg 3 (libpq) | 3.3.9, libpq 18.6 | `python:3.12-slim` |
| pgx | v5.13.0, Go 1.25.14 | `golang:1.25` |
| `psql` (libpq) | 18.7 | `postgres:18` |

Every driver runs the same steps in each mode: `sslmode=require`; `verify-full` without and with the certificate as
trusted root; direct TLS (`sslnegotiation=direct`); `channel_binding=require` and `disable`; then one session with a
simple-protocol statement, a prepared `INSERT`, a batch of three, a `COPY ... FROM STDIN`, a cancel of
`SELECT pg_sleep(5)`, six idle seconds, a dropped connection with another statement, and a new connection. `psql`
opens one connection per command, so it has no idle or dropped-connection step. Telemetry is off in every container
(`constr~no-internal-telemetry~1`). The containers reach the proxy on `host.testcontainers.internal`, so `verify-full`
in a container fails on the host name in `same-cert` mode; the JDBC driver connects to `localhost` and passes it.

## Results

| | JDBC | psycopg | pgx | psql |
|---|---|---|---|---|
| Startup | protocol 3.0; `user`, `database`, `client_encoding`, `DateStyle`, `TimeZone` | 3.0; `user`, `database` | 3.0; `user`, `database` | 3.0; `user`, `database`, `application_name` |
| TLS start | `SSLRequest`; direct TLS with ALPN `postgresql` | `SSLRequest` with ALPN `postgresql`; direct TLS | `SSLRequest` without ALPN; direct TLS with ALPN | as psycopg |
| Untrusted certificate with `verify-full` | refused | refused | refused | refused |
| Default `channel_binding` (`prefer`) behind `tls` | **login refused** | **login refused** | **login refused** | **login refused** |
| Default behind `plain` | logs in, SCRAM-SHA-256 | logs in | logs in | logs in |
| Default and `require` behind `same-cert` | logs in, SCRAM-SHA-256-PLUS | logs in | logs in | logs in |
| `channel_binding=require` behind `plain` | refused by the driver: no `-PLUS` offered | refused | refused | refused |
| Simple and extended protocol | both | both | both | both |
| Batch | 3 Executes per Sync | pipeline: 3 Executes per Sync | 3 Executes per Sync | `\startpipeline` |
| `COPY FROM STDIN` | yes | yes | yes | yes |
| Cancel | `CancelRequest` on a new connection, query ends with 57014 | as JDBC | context deadline: a `CancelRequest`, then pgx closes its own connection | as JDBC |
| After six idle seconds | works | works | works | — |
| After a dropped connection | the statement fails; a new connection works | as JDBC | as JDBC | — |
| OAUTHBEARER | not offered | offered (`oauth_issuer`, `oauth_client_id`, libpq 18) | offered (`pgconn/auth_oauth.go`) | offered (libpq 18) |

**Channel binding ties the login to the certificate the driver sees.** When PostgreSQL has TLS, it offers
`SCRAM-SHA-256-PLUS` and `SCRAM-SHA-256`. Every driver's default, `prefer`, then picks `-PLUS` and binds the login to the
hash of the server certificate it sees (`tls-server-end-point`). Behind a proxy with its own certificate, the hash
differs from PostgreSQL's, and PostgreSQL refuses: `28000 SCRAM channel binding check failed`. The proxy cannot repair
this: leaving `-PLUS` out of the offer makes the driver send the flag `y` ("I support binding, you do not"), which a
server that does support it refuses as a downgrade (RFC 5802), and the flag is part of the client's signed proof. So
a gateway that ends TLS keeps clients' defaults only if it presents PostgreSQL's own certificate, or talks to
PostgreSQL without TLS (DB-1).

The raw results and transcripts of a run are in `ddc-gateway/target/driver-protocol/results.md`.

## Decision (maintainer, 2026-12-08)

The gateway presents the reference database's own certificate and key and talks TLS to PostgreSQL (ADR-161), so a
password login's channel binding passes through and clients keep their drivers' defaults, also
`channel_binding=require`; the certificate names the gateway's host too, and both rotate together.
`pass-postgresql-statements-through-with-the-clients-own-login` builds it. The reference setup's gateway uses its own
certificate, which works there because Exasol's login has no channel binding; here it would be enough only for logins
without binding, such as OAUTHBEARER (`probe-postgresqls-openid-login`).

The relay must also carry: ALPN `postgresql` after an `SSLRequest` (libpq) and with direct TLS; pipelines of several
Executes before one Sync; `COPY`; and a `CancelRequest` on its own connection, also while the client's own connection
closes (pgx, DB-2).

# Database Issues

What each supported database really does where it differs from its documentation or from our assumptions, with
versions and steps to reproduce (`document-database-issue`). Entries are `DB-<n>`.

## PostgreSQL

### DB-1 SCRAM channel binding fails behind a proxy that ends TLS (SURPRISE)

* **Versions:** PostgreSQL 18.7 (`postgres:18`), pgjdbc 42.7.14, libpq 18.6 (psycopg 3.3.9), libpq 18.7 (`psql`),
  pgx v5.13.0; 2026-12-08.
* **What happens:** PostgreSQL with TLS offers `SCRAM-SHA-256-PLUS`. Every driver's default (`channel_binding=prefer`)
  picks it and binds the login to the certificate it sees. Behind a proxy with its own certificate the login fails with
  `28000 SCRAM channel binding check failed`. We assumed `prefer` falls back; it falls back only when the server offers
  no `-PLUS`. Leaving `-PLUS` out of the offer does not help: the driver's flag `y` is then refused as a downgrade
  (RFC 5802), and the flag is signed by the client's proof.
* **Reproduce:** `DriverProtocolProbeIT`, mode `tls`: `psql "host=<proxy> sslmode=require" -c 'SELECT 1'`.
* **Workaround:** the proxy presents PostgreSQL's own certificate (mode `same-cert`: every driver logs in, also with
  `channel_binding=require`), or talks to PostgreSQL without TLS (mode `plain`: defaults log in, `require` is refused),
  or the client sets `channel_binding=disable`.
* **Depends on it:** ADR-57, `pass-postgresql-statements-through-with-the-clients-own-login`,
  `doc/experiments/driver-protocol.md`.

### DB-2 pgx closes its connection when a context deadline cancels a statement (SURPRISE)

* **Versions:** pgx v5.13.0 against PostgreSQL 18.7; 2026-12-08.
* **What happens:** on a context deadline, pgx sends a `CancelRequest` on a new connection and then closes the
  connection of the statement itself (`timeout: context deadline exceeded`); the other drivers keep their connection
  after a cancel (57014).
* **Reproduce:** `DriverProtocolProbeIT`, step `cancel` of `probe.go`.
* **Workaround:** none needed; the gateway must accept a `CancelRequest` that arrives while the client's own
  connection closes.
* **Depends on it:** `pass-postgresql-statements-through-with-the-clients-own-login` (cancel relay).

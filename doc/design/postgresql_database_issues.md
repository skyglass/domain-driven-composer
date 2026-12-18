# PostgreSQL Database Issues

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
  `doc/experiments/driver-protocol.md`; ADR-161 and ADR-182: since 2026-12-10 the gateway presents a certificate of its
  own by default, so password clients set `channel_binding=disable`, and a refused binding answers with `E-PG-9`.

### DB-2 pgx closes its connection when a context deadline cancels a statement (SURPRISE)

* **Versions:** pgx v5.13.0 against PostgreSQL 18.7; 2026-12-08.
* **What happens:** on a context deadline, pgx sends a `CancelRequest` on a new connection and then closes the
  connection of the statement itself (`timeout: context deadline exceeded`); the other drivers keep their connection
  after a cancel (57014).
* **Reproduce:** `DriverProtocolProbeIT`, step `cancel` of `probe.go`.
* **Workaround:** none needed; the gateway must accept a `CancelRequest` that arrives while the client's own
  connection closes.
* **Depends on it:** `pass-postgresql-statements-through-with-the-clients-own-login` (cancel relay).

### DB-3 Percona's validator does not check the token's audience (LIMITATION)

* **Versions:** PostgreSQL 18.7 (`postgres:18`) with `pg_oidc_validator` 1.1.0 (commit `ba9c4cb`), Keycloak of the
  shared test environment; 2026-12-08.
* **What happens:** the validator checks the signature by `kid` from the issuer's JWKS, the issuer, the expiry, and the
  scope (`scp` or `scope`), but no `aud`. A token signed by the realm for another audience logs in.
* **Reproduce:** `PostgresqlOpenidLoginProbeIT`, case `other-audience` (`aud` `elsewhere`): `ok bank_app`.
* **Workaround:** the database-only scope `sgc-database` of the realm `sgc` (ADR-164), which only clients allowed to log
  in to the database receive; `pg_hba.conf` requires it (`scope="sgc-database"`), and a token without it is refused
  (`Access token contains no scopes`).
* **Depends on it:** ADR-164, `log-in-with-an-openid-token-through-the-postgresql-protocol`,
  `doc/experiments/postgresql-openid-login.md`.

### DB-4 libpq's device flow module ships only for libpq 19 (SURPRISE)

* **Versions:** `postgres:18` (Debian trixie, PGDG), libpq 18.7; package `libpq-oauth` 19.0-2.pgdg13+1; 2026-12-08.
* **What happens:** libpq 18 offers OAUTHBEARER but loads its device authorization flow from the separate module
  `libpq-oauth`. PGDG publishes it only for 19, and installing it upgrades `libpq5` to 19 beside `psql` 18. Without it,
  `psql` and psycopg with `oauth_issuer` and `oauth_client_id` cannot log in.
* **Reproduce:** `apt-get install libpq-oauth` in `postgres:18`; `apt-cache policy libpq5` before and after.
* **Workaround:** the test image of `PostgresqlOpenidImage` installs `libpq-oauth` (and thus libpq 19); a client that
  logs in with its own token callback (pgx, the JDBC driver of the gateway) needs no module.
* **Depends on it:** `PostgresqlOpenidLoginProbeIT` (cases `psql-device-flow` and `psycopg-device-flow`), `doc/experiments/postgresql-openid-login.md`.

### DB-5 libpq's device flow needs an HTTPS issuer (DOCUMENTED, SURPRISING)

* **Versions:** libpq 19 with `libpq-oauth`; 2026-12-08.
* **What happens:** libpq refuses an `http://` issuer and discovery URL; only `PGOAUTHDEBUG=UNSAFE` allows them, which
  also prints secrets. The shared Keycloak of the tests therefore serves HTTPS with the test CA
  (`https://keycloak:8443/realms/sgc`), and every container that talks to it trusts that CA.
* **Reproduce:** documented for libpq's `oauth_issuer` (PostgreSQL 18, "OAuth Authorization"); not run, since the
  probe serves HTTPS.
* **Workaround:** HTTPS with a trusted CA, as in production; never `PGOAUTHDEBUG=UNSAFE`.
* **Depends on it:** `KeycloakFixture`, `TestCertificateAuthority`, `PostgresqlOpenidLoginProbeIT`.

### DB-6 pgx sends the operating system's user unless the connection names one (SURPRISE)

* **Versions:** pgx v5.13.0; 2026-12-08.
* **What happens:** a token login with pgx's `OAuthTokenProvider` and no `user` in the connection string sends the
  operating system's user (`root` in a container). PostgreSQL then maps the token's subject against that user and
  refuses: `no match in usermap "sgc"`.
* **Reproduce:** `probe.go` of `PostgresqlOpenidLoginProbeIT` without `user=bank_app`.
* **Workaround:** the connection names the role the subject is mapped to (`user=bank_app`).
* **Depends on it:** `PostgresqlOpenidLoginProbeIT`, the user guide of token logins.

### DB-7 A partitioned table's unique constraints must contain the partition key (DOCUMENTED)

* **Versions:** PostgreSQL 18 (documented for every version with declarative partitioning); 2026-12-09.
* **What happens:** ADR-70 assumed a primary key `(stream_id, version)` on an event table partitioned by `recorded_at`.
  PostgreSQL refuses it: a primary key or unique constraint of a partitioned table must include all partition key
  columns (`0A000 unique constraint on partitioned table must include all partitioning columns`), so uniqueness holds
  only within one partition.
* **Reproduce:** `CREATE TABLE e (stream_id text, version bigint, recorded_at timestamptz, PRIMARY KEY (stream_id,
  version)) PARTITION BY RANGE (recorded_at);` (`PostgresqlDialectIT`).
* **Workaround:** the primary key `(stream_id, version, recorded_at)` and an unpartitioned `<aggregate>_stream(stream_id,
  version)` that every save updates from its expected version in the events' transaction (ADR-70).
* **Depends on it:** ADR-70, `generate-the-event-state-and-outbox-tables-in-the-dialect-of-a-plugin`,
  `save-and-load-an-aggregate-with-a-generated-repository`.

### DB-8 PostgreSQL's JDBC driver cannot log in with OAUTHBEARER (LIMITATION)

* **Versions:** pgjdbc 42.7.14 against PostgreSQL 18 with Percona's `pg_oidc_validator`; 2026-12-10.
* **What happens:** `define-a-pluggable-database-provider-spi` assumed that the PostgreSQL provider forwards a client's
  token through the JDBC driver. The driver implements only password, MD5, and SCRAM logins; when PostgreSQL asks for
  SASL `OAUTHBEARER`, it fails with `unsupported authentication type` before a statement runs, and its
  `AuthenticationPlugin` supplies only passwords.
* **Reproduce:** `jdbc:postgresql://<host>/<db>?sslmode=verify-full` with a role whose `pg_hba.conf` line is `oauth`,
  the token as the password; the driver's `ConnectionFactoryImpl` knows no OAUTHBEARER.
* **Workaround:** the provider gives the driver a socket of an in-process login shim, which opens TLS to PostgreSQL,
  answers OAUTHBEARER with the client's token by the gateway's own login code, and then relays the session to the driver
  unchanged; password logins pass through the shim, and the driver runs SCRAM itself (maintainer, 2026-12-10).
* **Depends on it:** ADR-145, ADR-151, `define-a-pluggable-database-provider-spi`,
  `serve-the-gateways-database-neutral-protocol-over-websocket`, `connect-with-the-jdbc-driver`.

### DB-9 PostgreSQL's JDBC driver reports `timestamptz` as `TIMESTAMP` and refuses it as `LocalDateTime` (SURPRISE)

* **Versions:** pgjdbc 42.7.14 against PostgreSQL 18.7 (`postgres:18`); 2026-12-11.
* **What happens:** `ResultSetMetaData.getColumnType` answers `Types.TIMESTAMP` (93) for a `timestamptz` column and
  `Types.TIME` (92) for `timetz`, not `TIMESTAMP_WITH_TIMEZONE` or `TIME_WITH_TIMEZONE`; only the type name tells them
  apart. `getObject(column, LocalDateTime.class)` on such a column is refused: `Cannot convert the column of type
  TIMESTAMPTZ to requested type java.time.LocalDateTime.` We assumed the JDBC type tells a time zone apart.
* **Reproduce:** `SELECT TIMESTAMPTZ '2026-12-08 09:59:30+01'` through PostgreSQL's driver, then
  `getMetaData().getColumnType(1)` and `getObject(1, LocalDateTime.class)`; found by `SgcJdbcBenchmarkIT` on a
  transfer's `booked_at`, now in the conformance corpus.
* **Workaround:** the PostgreSQL provider names `timestamptz` and `timetz` as zoned type names, which the provider
  session reads as `OffsetDateTime` and `OffsetTime`, while it still announces PostgreSQL's driver's types (93 and 92),
  so that `sgc-jdbc` answers as that driver does.
* **Depends on it:** `JdbcProviderSession`, `PostgresqlDatabaseProvider`, ADR-153, the conformance corpus of
  `connect-with-the-jdbc-driver`.

### DB-10 A superuser's `DROP OWNED BY` keeps a database privilege another grantor gave (SURPRISE)

* **Versions:** PostgreSQL 18.7 (`postgres:18`); 2026-12-13.
* **What happens:** a DBA without superuser, holding `CREATE, TEMPORARY ON DATABASE sgc` with grant option, grants
  `CREATE ON DATABASE sgc` to a role it created. The superuser's `DROP OWNED BY` of that role leaves the privilege
  (`teller=C/sgc_dba` in `datacl`), and `DROP ROLE` then fails: `role "teller" cannot be dropped because some objects
  depend on it`, `privileges for database sgc`. The superuser's `REVOKE ... GRANTED BY sgc_dba` is refused with
  `grantor must be current user`. We assumed that the superuser's `DROP OWNED BY` revokes every privilege of the role.
* **Reproduce:** as the DBA of the block `dba` of the user guide's page "Set up the database", apply
  `client-login-with-password` and `client-creates-schemas`; then, as the superuser, `DROP OWNED BY <role>` and
  `DROP ROLE <role>`.
* **Workaround:** the DBA who granted the privileges drops the role: its `DROP OWNED BY` revokes them, since it acts as
  the roles it created (`createrole_self_grant`). Every DBA fixture drops what it created as that DBA.
* **Depends on it:** `FreshDatabaseSetup`, `SharedTestDatabase.asDba`, every DBA fixture, ADR-59.

### DB-11 A failed JDBC batch marks every statement as failed, and `EXECUTE` cannot type its own parameters (SURPRISE)

* **Versions:** PostgreSQL 18.7 (`postgres:18`), pgjdbc 42.7.14; 2026-12-15.
* **What happens:** (1) When one statement of a JDBC batch fails, pgjdbc throws `BatchUpdateException` with every update
  count `EXECUTE_FAILED` (-3), the ones before it included, and the transaction is aborted (`25P02`); only the
  message names the failing entry ("Batch entry 1"). We assumed the counts show which statement failed. (2) A client's
  statement with `$1` markers prepared on the server (`PREPARE w AS ...`) infers its parameter types, but a JDBC
  `EXECUTE w(?, ?)` with untyped values (`Types.OTHER`) is refused with `42P18` "could not determine data type of
  parameter $1": the outer `EXECUTE` is a utility statement, whose own parameters PostgreSQL does not type. We assumed
  the values would be converted to the prepared statement's types.
* **Reproduce:** `BatchApplyProbeIT`; for (2), `PREPARE w AS INSERT INTO t (id) VALUES ($1)`, then a JDBC
  `PreparedStatement` of `EXECUTE w(?)` with `setObject(1, "1", Types.OTHER)`.
* **Workaround:** the applier runs each log transaction in a savepoint of its own and each write alone, so the failing
  statement names its transaction (ADR-210); it passes the values to `EXECUTE` as escaped untyped string literals
  (`E'...'`), which PostgreSQL converts to the inferred types.
* **Depends on it:** `PostgresqlLogApplier`, ADR-210.

### DB-12 pgjdbc prepares its `COMMIT` once and afterwards only binds it (SURPRISE)

* **Versions:** PostgreSQL 18.7 (`postgres:18`), pgjdbc 42.7.14; 2026-12-18.
* **What happens:** with autocommit off, pgjdbc sends `BEGIN` as a simple query before a transaction's first
  statement, and `Connection.commit()` runs its own `COMMIT` as a named statement of the extended protocol: the
  first commit of a connection sends `Parse`, every later one only `Bind` and `Execute` of the same name. We assumed
  a driver parses every statement it runs, so the gateway decided each statement at its `Parse`; the second commit of
  a pooled connection reached the database without the gateway seeing it, and a transaction of held asynchronous
  writes ended without them, without an error. After a `ROLLBACK` the `COMMIT` had not been prepared yet, so the
  same sequence worked.
* **Reproduce:** the scenario `scn~write-intake.asynchronous-write-acceptor-takes-a-transaction-after-a-committed-synchronous-one~1`:
  one connection with autocommit off commits `SELECT 1`, then writes `/* sgc: async */ INSERT ...` and commits.
* **Workaround:** the PostgreSQL session relay decides a named statement it passed to the database again at each
  `Bind`, from its text, and answers it itself when the decision is no longer to pass it.
* **Depends on it:** `PostgresqlSessionRelay`, `dsn~buffered-asynchronous-writes~1`.

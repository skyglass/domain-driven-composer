# Connect with the JDBC Driver

`ddc-jdbc` is the gateway's own JDBC driver. It speaks the gateway's database-neutral protocol over WebSocket, so the
same driver reaches every database the gateway serves, logs in with a password, a Keycloak token, or a client's ID and
secret, and gives the answers PostgreSQL's own driver gives.

## Which driver to use

| You want | Use |
|---|---|
| exactly PostgreSQL's behaviour, through the gateway | PostgreSQL's own driver, with the gateway's host and port 5432 ([Connecting through the gateway](README.md#connecting-through-the-gateway)) |
| a database other than PostgreSQL behind the gateway, a client secret as login, or the gateway's protocol | `ddc-jdbc`, with `jdbc:ddc:` |

Both drivers can be on the same class path: `ddc-jdbc` answers only URLs that start with `jdbc:ddc:`, and PostgreSQL's
driver keeps `jdbc:postgresql:`.

## Add the driver

An application adds the plain jar; it needs Java 17 and brings Jackson and the error codes with it:

```xml
<dependency>
    <groupId>io.github.skyglass.ddc</groupId>
    <artifactId>ddc-jdbc</artifactId>
    <version>${ddc.version}</version>
</dependency>
```

A JDBC tool such as DBeaver or CloudBeaver loads one file: upload `ddc-jdbc-<version>-all.jar`, which holds everything,
with Jackson moved into the driver's own package, so it never meets the tool's own Jackson. The driver class is
`io.github.skyglass.ddc.jdbc.DdcDriver`.

## Connect

```text
jdbc:ddc://gateway.bank.example:8765/rewind-bank?sslrootcert=gateway-ca.pem
```

```java
Properties login = new Properties();
login.setProperty("user", "bank-app");
login.setProperty("password", System.getenv("BANK_APP_SECRET"));
login.setProperty("login", "client-secret");
try (Connection connection = DriverManager.getConnection("jdbc:ddc://gateway.bank.example/rewind-bank", login);
        ResultSet rows = connection.createStatement().executeQuery("SELECT account_id, balance FROM account_state")) {
    while (rows.next()) {
        System.out.println(rows.getString(1) + " " + rows.getBigDecimal(2));
    }
}
```

The database in the URL names the reference database, as with PostgreSQL's protocol. Options go in the URL or in the
connection properties; the properties win, and names are case-insensitive:

| Option | Default | Meaning |
|---|---|---|
| port in the URL | `8765` | the gateway's WebSocket port (`ddc.gateway.ws.port`) |
| `user`, `password` | none | the database role and its password, or the client ID and secret with `login=client-secret` |
| `accessToken` | none | an OpenID access token of the realm, sent as the login; the database checks it |
| `refreshToken` | none | a person's OpenID refresh token of a public client of the realm, such as `ddc-console`: the gateway exchanges it for her access token and renews that token, so the session outlives one access token ([Log in with a refresh token](log-in-with-an-openid-token.md#log-in-with-a-refresh-token)) |
| `login` | `password`, or `token` with a token | `password`, `token`, or `client-secret`: with `client-secret` the gateway exchanges the client's ID and secret for its token, and the session runs as the role the token maps to |
| `ddc.tokenSupplier` | none | a connection property only: a `java.util.function.Supplier<String>` that gives a fresh token for each login |
| `sslmode` | `verify-full` | `verify-full` checks the certificate and its host, `verify-ca` the certificate only, `require` encrypts without checking |
| `sslrootcert` | the JVM's trust | a PEM file with the CA or certificate to trust |
| `sslfingerprint` | none | the SHA-256 fingerprint of the gateway's certificate, in hex, to pin it |
| `currentSchema` | the role's search path | the schema unqualified names resolve in |
| `ApplicationName` | `ddc-jdbc` | the application's name; the database session shows it in `pg_stat_activity.application_name` |
| `readOnly` | `false` | the connection's transactions are read-only; a write is refused with SQLSTATE `25006` |
| `defaultRowFetchSize` | `0`, the gateway's chunk size | how many rows a result fetches at a time |
| `fetchesAhead` | `2` | how many fetches of a result are on their way while the application reads the rows it has; `0` fetches one chunk at a time, only when the application asks for the next row |
| `loginTimeout` | `10` | how many seconds connecting and logging in may take |

A secret never appears in a log or an error: the driver prints it as `***`.

## Connect DBeaver or CloudBeaver

Both tools load `ddc-jdbc` as a driver and then show the gateway's schemas, tables, and columns, run queries, and edit
rows in their grid, with your own login.

**CloudBeaver** (Community Edition): use the image of the module `ddc-cloudbeaver`, which adds the driver with a
plugin, because CloudBeaver Community Edition adds no driver at run time. Build it from a folder that holds
`ddc-cloudbeaver/src/main/docker/Dockerfile`, the plugin jar as `ddc-cloudbeaver.jar`, and the self-contained jar
`ddc-jdbc-<version>-all.jar` as `ddc-jdbc.jar`. Then choose **Domain-Driven Composer (ddc-jdbc)** in the new
connection's driver list.

**DBeaver**: in **Database > Driver Manager**, choose **New**, then:

| Field | Value |
|---|---|
| Driver name | `Domain-Driven Composer (ddc-jdbc)` |
| Driver type | Generic |
| Class name | `io.github.skyglass.ddc.jdbc.DdcDriver` |
| URL template | `jdbc:ddc://{host}:{port}/{database}` |
| Default port | `443` |
| Libraries | the self-contained jar, `ddc-jdbc-<version>-all.jar` |

**The template**, the same in both tools: the URL
`jdbc:ddc://gateway.example.com:443/bank?provider=postgresql`, and one of two logins:

* **A PostgreSQL password:** your role as the user name and its password. A wrong password shows
  `E-DDC-58: The database refused the password of role 'ben'.` with what to check.
* **A pasted token:** add `&login=token` to the URL, your role as the user name, and the access token as the
  password. The template keeps no secret unless you let the tool save it. When the token expires, the gateway ends the
  session with `E-JDBC-31`; paste a fresh token and connect again.

When the gateway's certificate comes from your own certificate authority, add `&sslrootcert=<path to its
certificate>` to the URL.

## When a connection drops

Name several instances in the URL, `jdbc:ddc://gw-1.bank.example,gw-2.bank.example/rewind-bank`, or one address with
Traefik in front of them. The driver connects to the first instance that answers. When its connection drops, or when an
instance drains (`E-DDC-42`), is full (`E-DDC-41`), or ends a session whose token expired, the driver connects again
before the next statement: to the next instance of the URL, or to the same address, where Traefik picks a running
instance. The application sees no error, and the session's schema, read-only setting, and autocommit come along.

The driver never sends a statement twice, because the database may already have applied it:

| What was under way | What the application gets | What to do |
|---|---|---|
| nothing, between statements | no error | nothing |
| a statement in autocommit | `E-JDBC-29`, SQLSTATE `08006` | check whether it took effect, such as whether the transfer was booked, before running it again |
| a transaction | `E-JDBC-30`, SQLSTATE `08006`, once | run the transaction again: the database rolled it back |
| a commit | `E-JDBC-33`, SQLSTATE `08007` (the transaction's outcome is unknown) | check whether the transaction was committed |
| an open result or a prepared statement of the old connection | `E-JDBC-32` for the result; a prepared statement is prepared again | run the statement again |

A token login connects again with a fresh token from `ddc.tokenSupplier`. A token given as `accessToken` cannot be
renewed: after it expired, the next statement fails with `E-JDBC-31`, SQLSTATE `28000`; give the driver a token supplier,
or log in with `login=client-secret`, whose tokens the gateway renews.

## What a statement does

* Statements, prepared statements with `?` parameters, batches, transactions with `commit` and `rollback`,
  `Statement.cancel` from another thread (SQLSTATE `57014`), and `setQueryTimeout` work as with PostgreSQL's driver;
  savepoints are not supported yet.
* A large result comes in chunks; in autocommit the gateway reads it with a cursor inside a transaction of its own, and
  the client still sees autocommit. A second statement while a result is open first reads the rest of that result
  into memory, as PostgreSQL's driver does in autocommit.
* A refusal of the database comes through unchanged, with its SQLSTATE and message, such as `42501` for a role
  without the grant. A refusal of the driver has an `E-JDBC-<n>` code and says what to do.
* `DatabaseMetaData` lists catalogs, schemas, tables, columns, keys, and types, so a JDBC tool's navigator works.

The gateway compares the driver with PostgreSQL's own driver on a corpus of reads, writes, prepared statements,
batches, large results, transactions, metadata, and errors. One difference is deliberate: a type of the database's own
(`Types.OTHER`, such as `jsonb`) comes back as its text in a `String`, because PostgreSQL's `PGobject` is a class of
PostgreSQL's driver. Arrays are `java.sql.Array`s; `Array.getResultSet` is not supported.

## What it costs

Measured against PostgreSQL's own driver connected straight to PostgreSQL, on Rewind Bank's data, with Traefik in
front of the gateway, all on one machine ([the full results](../experiments/ddc-jdbc-benchmark.md)):

| | PostgreSQL's driver, direct | PostgreSQL's driver, through the gateway | `ddc-jdbc` |
|---|---|---|---|
| a single-row read (median) | 0.04 ms | 0.16 ms | 0.33 ms |
| a transaction of three statements (median) | 0.20 ms | 0.84 ms | 1.06 ms |
| batch inserts | 167 000 rows/s | 123 000 rows/s | 137 000 rows/s |
| a result of 100 000 rows, in chunks of 1000 | 39 ms | 77 ms | 72 ms |

So a statement costs under a millisecond more, and an application that runs statements one after another on one
connection does fewer of them per second than on a direct connection. A large result takes about twice as long as
direct on both protocols; `ddc-jdbc` keeps two fetches on their way while the application reads (`fetchesAhead`), which
makes it a little faster than PostgreSQL's driver through the gateway. Closing the rest of the gap is planned on a
production-like environment.

## For the DBA: a result holds a transaction while it is read

A client that reads a large result in autocommit holds the gateway's implicit transaction open until the last chunk
(ADR-187). When the client reads nothing for `ddc.gateway.ws.idle-cursor-timeout` (30 s), the gateway keeps the rest
of the result in memory and ends that transaction; a rest above `ddc.gateway.ws.idle-cursor-max-bytes` (16 MiB) is
closed instead: the client still reads the rows the driver already holds (its current chunk and those of its
`fetchesAhead` fetches), and its next fetch beyond them gets SQLSTATE `54000` with `E-SPI-6`. The meter
`ddc.gateway.ws.idle-cursors` counts both, by `outcome`. Until then:

* The session shows `idle in transaction` between chunks, so `idle_in_transaction_session_timeout` ends a client that
  pauses longer than it between two fetches. Keep it above `ddc.gateway.ws.idle-cursor-timeout`, so that the gateway
  ends the transaction first and the client keeps its session.
* The open transaction holds back `VACUUM` on the tables it read until the result ends.
* `ALTER TABLE`, `DROP`, and `TRUNCATE` of a table wait until a result that reads it ends; inserts and updates do not
  wait.

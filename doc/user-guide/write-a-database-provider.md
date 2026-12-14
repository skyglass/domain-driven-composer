# Write a Database Provider

Everything the gateway knows about one database lives in its **database provider**: a jar beside the gateway. The
gateway finds it at startup, and a reference names it by the scheme of its address:

```properties
ddc.gateway.references.rewind-bank.url=postgresql://db.bank.example:5432/bank
```

PostgreSQL's provider ships with the gateway. To support another database, write a provider, prove it with the
compatibility kit, and put its jar on the gateway's class path. You don't change the gateway.

## The interfaces

A provider implements `io.github.skyglass.ddc.database.spi.DatabaseProvider` of `ddc-database-spi`:

| Method | What it does |
|---|---|
| `name()` | the provider's name, which is also its addresses' scheme, such as `postgresql` |
| `capabilities()` | what it can do: `PASSWORD_LOGIN`, `TOKEN_LOGIN`, `TRANSACTIONS`, `PREPARED_STATEMENTS`, `BATCHES`, `NATIVE_WIRE_PROTOCOL` |
| `open(endpoint, login)` | a `ProviderSession` on its database, opened with the client's own login, so that the database authenticates the client and its grants decide |
| `sharesConnectionsBetweenTransactions()` | whether sessions of one login share a connection between their transactions; `false` by default |
| `wireProtocolServer()`, `statementAnalyzer()`, `sqlDialect()` | its optional parts: its database's own wire protocol, its grammar, and the dialect of the generated tables |

A `ProviderSession` runs statements (`execute`, `executeBatch`, `prepare`), fetches results in chunks
(`ResultRows.fetch`), runs transactions (`setAutocommit`, `commit`, `rollback`), stops a running statement from
another thread (`cancel`), and answers questions about the database's structure (`metadata`) in the layout of
`java.sql.DatabaseMetaData`. Each result column carries its neutral type, as `java.sql.JDBCType` names it
(`NUMERIC`, `VARCHAR`), and the database's own type name.

The rules every provider keeps:

* **The client's own login.** `LoginCredentials` is a `Password` or a `Token`. Never log them, and never put them in a
  message: both show `***`.
* **The database's errors, unchanged.** Throw `ProviderException` with the database's SQLSTATE and message.
* **Only its own session fails.** The gateway wraps every session in `GuardedProviderSession`, so an unchecked
  exception from your provider ends that one session with `E-SPI-2`. Other sessions keep running.
* **TLS that verifies the database.** `ProviderEndpoint.tls()` verifies the database's certificate and host name; use
  it for every connection.

If your database has a JDBC driver, open its connection and wrap it in `JdbcProviderSession`, which maps statements,
results, metadata, and errors onto the SPI.

## Register it

List your class in `META-INF/services/io.github.skyglass.ddc.database.spi.DatabaseProvider` of your jar:

```text
com.example.ddc.ExampleDatabaseProvider
```

## Prove it with the compatibility kit

`DatabaseProviderCompatibilityKit` of `ddc-test-support` is the contract every provider passes. Extend it in a test
of your provider and name your database, a login, and the few statements that differ between databases:

```java
class ExampleProviderCompatibilityIT extends DatabaseProviderCompatibilityKit {
    @Override protected DatabaseProvider provider() { return new ExampleDatabaseProvider(); }
    @Override protected ProviderEndpoint endpoint() { return testDatabase(); }
    @Override protected LoginCredentials login() { return new LoginCredentials.Password("ben", password()); }
    @Override protected LoginCredentials wrongLogin() { return new LoginCredentials.Password("ben", "wrong".toCharArray()); }
    @Override protected String currentRoleQuery() { return "SELECT current_user"; }
    @Override protected String longStatement() { return "SELECT pg_sleep(30)"; }
    @Override protected String connectionQuery() { return "SELECT pg_backend_pid()"; }
}
```

The kit logs in, refuses a wrong login, keeps the database's errors, fetches in chunks, runs batches, prepared
statements, and transactions, answers metadata, cancels a running statement, and checks that a failing provider ends
only its own session. If your provider says it shares connections, the kit proves that too. Its tests use standard
SQL on a table of their own, which they drop afterwards, so the login's role must be allowed to create a table in its
default schema.

## Plug it in

Put the jar on the gateway's class path, for example in the directory of `loader.path`, and restart the instance.
Readiness lists the providers the instance found:

```shell
curl --http2-prior-knowledge http://gateway:8080/actuator/health/readiness
{"status":"UP","components":{"databaseProviders":{"status":"UP","details":{"providers":["postgresql","example"]}}, ...}}
```

An instance refuses to start, and says what to do, when:

| Code | Cause | What to do |
|---|---|---|
| `E-DDC-47` | a provider's jar cannot be loaded, for example a class is missing or its constructor fails | replace the jar with one built for this gateway's version, or remove it |
| `E-DDC-48` | two providers share a name; the message names both jars | remove one of them |
| `E-DDC-49` | a reference's address names a provider that is not installed; the message lists the installed ones | install the provider, or correct `ddc.gateway.references.<name>.url` |

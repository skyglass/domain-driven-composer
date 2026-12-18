# Write Synchronously or Asynchronously

Each transaction chooses how it is answered. A **synchronous** write is answered by the database, with its rows, as
without the gateway. An **asynchronous** write is answered as soon as it is durable in the gateway's write log, and the
gateway applies it to the database a moment later: the client gets 0 rows and a notice with `W-SGC-96` and the
transaction's ID, and `SHOW GATEWAY OUTCOME` tells it when the write was applied
([The buffered write log](README.md#the-buffered-write-log)).

The client marks a transaction's first write:

```sql
/* sgc: sync */ INSERT INTO transfers.transfer (id, amount) VALUES (1001, 10);
/* sgc: async key='transfer-1002' */ INSERT INTO transfers.transfer (id, amount) VALUES (1002, 10);
```

The key is the transaction's idempotency key: a resend with the same key is answered as the first one was, and
`SHOW GATEWAY OUTCOME '<key>'` finds the transaction by it. A client whose driver drops comments chooses with
`SET sgc.write_mode = 'async'` instead; the JDBC driver, psycopg 3, and pgx v5 all keep the marker.

The examples below do the same in each language: they write one row synchronously, one asynchronously, and ask for the
asynchronous one's outcome. They read the gateway's host and port (Traefik's, `5432` by default), the login, and the
gateway's CA certificate from the environment:

| Variable | Meaning |
|---|---|
| `SGC_HOST`, `SGC_PORT` | the gateway, behind Traefik |
| `SGC_USER`, `SGC_PASSWORD` | the client's own database login, or its role and an [OpenID token](log-in-with-an-openid-token.md) as the password |
| `SGC_CA` | the PEM file of the CA that signed the gateway's certificate |
| `TRANSFER_ID`, `TRANSFER_KEY` | the rows to write and the asynchronous write's key, `1001` and `transfer-1002` by default |

Each prints:

```text
synchronous: 1 row
asynchronous: 0 rows, W-SGC-96: The transaction '3f9c…' is in the write log of the schema 'transfers': the gateway applies it to the database later, and its rows are not counted.
outcome: applied
```

A password login adds `channel_binding=disable` (`channelBinding=disable` in JDBC), because the gateway presents a
certificate of its own ([Choosing the certificate](README.md#choosing-the-certificate)); a token login needs nothing.
The role needs the grants its writes need, also for an asynchronous write, which the gateway checks before it takes
it ([Set up the database](set-up-the-database.md)). For now the examples write their values into the statement:
an asynchronous write takes parameters bound as text, but the drivers bind numbers in binary by default, which the
gateway refuses with `E-PG-10`.

## Java

With PostgreSQL's JDBC driver. JDBC shows the notice as the statement's warning in autocommit, and as the connection's
warning after `commit()` in a transaction. The gateway's own driver, `sgc-jdbc`, answers the same way
([Connect with the JDBC driver](connect-with-the-jdbc-driver.md)).

```java
import java.io.PrintStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/** Write synchronously and asynchronously through the gateway with PostgreSQL's JDBC driver. */
public final class WriteModesExample {
    private WriteModesExample() {
    }

    public static void main() throws SQLException {
        final int transfer = Integer.parseInt(System.getenv().getOrDefault("TRANSFER_ID", "1001"));
        final String url = "jdbc:postgresql://" + System.getenv("SGC_HOST") + ":"
                + System.getenv().getOrDefault("SGC_PORT", "5432") + "/rewind-bank?sslmode=verify-full&sslrootcert="
                + System.getenv("SGC_CA") + "&channelBinding=disable";
        write(url, System.getenv("SGC_USER"), System.getenv("SGC_PASSWORD"), transfer,
                System.getenv().getOrDefault("TRANSFER_KEY", "transfer-" + (transfer + 1)), System.out);
    }

    static void write(final String url, final String user, final String password, final int transfer,
            final String key, final PrintStream out) throws SQLException {
        try (Connection connection = DriverManager.getConnection(url, user, password);
                Statement statement = connection.createStatement()) {
            final int synchronous = statement.executeUpdate(
                    "/* sgc: sync */ INSERT INTO transfers.transfer (id, amount) VALUES (" + transfer + ", 10)");
            out.println("synchronous: " + synchronous + " row");

            final int asynchronous = statement.executeUpdate("/* sgc: async key='" + key
                    + "' */ INSERT INTO transfers.transfer (id, amount) VALUES (" + (transfer + 1) + ", 10)");
            out.println("asynchronous: " + asynchronous + " rows, " + statement.getWarnings().getMessage());

            try (ResultSet outcome = statement.executeQuery("SHOW GATEWAY OUTCOME '" + key + "' WAIT '10 s'")) {
                outcome.next();
                out.println("outcome: " + outcome.getString("state"));
            }
        }
    }
}
```

### A producer that resends after a lost answer

A feed that sends its writes at least once names itself as a producer, with an epoch and a sequence number
([Producers and deadlines](README.md#producers-and-deadlines)). When the answer of a write is lost, it sends the same
write again with the same key and sequence number, and the gateway answers the resend with the first write's
transaction ID, without taking it twice. The start time is a good epoch: a producer that starts again sends a higher
one, from sequence number 1.

```java
import java.io.PrintStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * A producer that sends its asynchronous writes at least once: it resends a write whose answer was lost with the same
 * key and sequence number, and the gateway answers the resend as it answered the first.
 */
public final class ProducerResendExample {
    private ProducerResendExample() {
    }

    static void send(final String url, final String user, final String password, final String producer,
            final int firstTransfer, final PrintStream out) throws SQLException {
        final long epoch = System.currentTimeMillis();
        try (Connection connection = DriverManager.getConnection(url, user, password);
                Statement statement = connection.createStatement()) {
            out.println("first: " + write(statement, producer, epoch, 1, firstTransfer));
            out.println("resend: " + write(statement, producer, epoch, 1, firstTransfer));
            out.println("next: " + write(statement, producer, epoch, 2, firstTransfer + 1));
            try (ResultSet outcome = statement.executeQuery(
                    "SHOW GATEWAY OUTCOME '" + key(producer, epoch, 2) + "' WAIT '10 s'")) {
                outcome.next();
                out.println("outcome: " + outcome.getString("state"));
            }
        }
    }

    private static String write(final Statement statement, final String producer, final long epoch, final int seq,
            final int transfer) throws SQLException {
        statement.clearWarnings();
        statement.executeUpdate("/* sgc: async key='" + key(producer, epoch, seq) + "' producer='" + producer
                + "' epoch='" + epoch + "' seq='" + seq + "' */ INSERT INTO transfers.transfer (id, amount) VALUES ("
                + transfer + ", 10)");
        return statement.getWarnings().getMessage();
    }

    private static String key(final String producer, final long epoch, final int seq) {
        return producer + "-" + epoch + "-" + seq;
    }
}
```

It prints the same transaction ID for the first write and its resend, another one for the next write, and
`outcome: applied`.

## Python

With psycopg 3, whose notice handler receives the notice.

```python
"""Write synchronously and asynchronously through the gateway with psycopg 3."""
import os

import psycopg
from psycopg.rows import dict_row

transfer = int(os.environ.get("TRANSFER_ID", "1001"))
key = os.environ.get("TRANSFER_KEY", f"transfer-{transfer + 1}")
conninfo = (f"host={os.environ['SGC_HOST']} port={os.environ.get('SGC_PORT', '5432')} dbname=rewind-bank "
            f"user={os.environ['SGC_USER']} password={os.environ['SGC_PASSWORD']} "
            f"sslmode=verify-full sslrootcert={os.environ['SGC_CA']} channel_binding=disable")

with psycopg.connect(conninfo, autocommit=True, row_factory=dict_row) as connection:
    notices = []
    connection.add_notice_handler(lambda notice: notices.append(notice.message_primary))

    written = connection.execute(
        f"/* sgc: sync */ INSERT INTO transfers.transfer (id, amount) VALUES ({transfer}, 10)")
    print(f"synchronous: {written.rowcount} row")

    written = connection.execute(
        f"/* sgc: async key='{key}' */ INSERT INTO transfers.transfer (id, amount) VALUES ({transfer + 1}, 10)")
    print(f"asynchronous: {written.rowcount} rows, {notices[-1]}")

    outcome = connection.execute(f"SHOW GATEWAY OUTCOME '{key}' WAIT '10 s'").fetchone()
    print(f"outcome: {outcome['state']}")
```

## Go

With pgx v5, whose `OnNotice` receives the notice.

```go
// Write synchronously and asynchronously through the gateway with pgx v5.
package main

import (
	"context"
	"fmt"
	"os"
	"strconv"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgconn"
)

func main() {
	ctx := context.Background()
	transfer, _ := strconv.Atoi(env("TRANSFER_ID", "1001"))
	key := env("TRANSFER_KEY", fmt.Sprintf("transfer-%d", transfer+1))
	config, err := pgx.ParseConfig(fmt.Sprintf(
		"host=%s port=%s dbname=rewind-bank user=%s password=%s sslmode=verify-full sslrootcert=%s "+
			"channel_binding=disable",
		os.Getenv("SGC_HOST"), env("SGC_PORT", "5432"), os.Getenv("SGC_USER"), os.Getenv("SGC_PASSWORD"),
		os.Getenv("SGC_CA")))
	check(err)
	var notice string
	config.OnNotice = func(_ *pgconn.PgConn, received *pgconn.Notice) { notice = received.Message }
	connection, err := pgx.ConnectConfig(ctx, config)
	check(err)
	defer connection.Close(ctx)

	written, err := connection.Exec(ctx, fmt.Sprintf(
		"/* sgc: sync */ INSERT INTO transfers.transfer (id, amount) VALUES (%d, 10)", transfer))
	check(err)
	fmt.Printf("synchronous: %d row\n", written.RowsAffected())

	written, err = connection.Exec(ctx, fmt.Sprintf(
		"/* sgc: async key='%s' */ INSERT INTO transfers.transfer (id, amount) VALUES (%d, 10)", key, transfer+1))
	check(err)
	fmt.Printf("asynchronous: %d rows, %s\n", written.RowsAffected(), notice)

	rows, err := connection.Query(ctx, fmt.Sprintf("SHOW GATEWAY OUTCOME '%s' WAIT '10 s'", key))
	check(err)
	outcome, err := pgx.CollectOneRow(rows, pgx.RowToMap)
	check(err)
	fmt.Printf("outcome: %s\n", outcome["state"])
}

func env(name, otherwise string) string {
	if value, found := os.LookupEnv(name); found {
		return value
	}
	return otherwise
}

func check(err error) {
	if err != nil {
		fmt.Println("error:", err)
		os.Exit(1)
	}
}
```

## Migrate from the reference setup's database to the gateway

In the reference setup each client connects straight to its database. Through the gateway it keeps its driver, its
login, and its SQL, and changes where it connects and which certificate it trusts. An application that wants the
gateway's protocol, or a database other than PostgreSQL behind it, takes the gateway's own JDBC driver, `sgc-jdbc`.

| Setting | Before, straight to the database | After, through the gateway |
|---|---|---|
| host and port | the database's, `5432` | the gateway's behind Traefik: `5432` for PostgreSQL's protocol, `8765` for `sgc-jdbc` |
| database | the database's name | the reference's name, such as `rewind-bank` ([Connecting through the gateway](README.md#connecting-through-the-gateway)) |
| certificate the client trusts | the CA of the database's certificate | the CA of the gateway's own certificate |
| `sslmode` | any | `verify-full`: the gateway takes encrypted connections only (`E-PG-4`) |
| channel binding | the driver's default | `channel_binding=disable` with a password login (`E-PG-9` otherwise); a token login keeps the default |
| login | the database role and its password | the same role and password, or an [OpenID token](log-in-with-an-openid-token.md) as the password; with `sgc-jdbc` also a client's ID and secret (`login=client-secret`) |
| several hosts, `target_session_attrs` | the driver picks a database | one host: Traefik spreads the clients over the gateway's instances |
| write mode | every write is answered by the database | the same by default; mark a transaction `/* sgc: async */` to have it answered once it is durable |

The "after" examples are the ones above, which the build runs against the gateway.

### Java with `sgc-jdbc`

Before, with PostgreSQL's driver:

```text
jdbc:postgresql://db.bank.example:5432/bank?sslmode=verify-full&sslrootcert=db-ca.pem
```

After, a pool of `sgc-jdbc` connections ([Connect with the JDBC driver](connect-with-the-jdbc-driver.md)):

```java
final HikariDataSource pool = new HikariDataSource();
pool.setJdbcUrl("jdbc:sgc://" + host + ":" + port + "/rewind-bank?sslrootcert=" + ca);
pool.setUsername(user);
pool.setPassword(password);
```

### Python with psycopg

Before:

```text
host=db.bank.example port=5432 dbname=bank user=teller password=... sslmode=verify-full sslrootcert=db-ca.pem
```

After:

```python
conninfo = (f"host={os.environ['SGC_HOST']} port={os.environ.get('SGC_PORT', '5432')} dbname=rewind-bank "
            f"user={os.environ['SGC_USER']} password={os.environ['SGC_PASSWORD']} "
            f"sslmode=verify-full sslrootcert={os.environ['SGC_CA']} channel_binding=disable")
```

### Go with pgx

Before:

```text
host=db.bank.example port=5432 dbname=bank user=teller password=... sslmode=verify-full sslrootcert=db-ca.pem
```

After:

```go
config, err := pgx.ParseConfig(fmt.Sprintf(
	"host=%s port=%s dbname=rewind-bank user=%s password=%s sslmode=verify-full sslrootcert=%s "+
		"channel_binding=disable",
	os.Getenv("SGC_HOST"), env("SGC_PORT", "5432"), os.Getenv("SGC_USER"), os.Getenv("SGC_PASSWORD"),
	os.Getenv("SGC_CA")))
```

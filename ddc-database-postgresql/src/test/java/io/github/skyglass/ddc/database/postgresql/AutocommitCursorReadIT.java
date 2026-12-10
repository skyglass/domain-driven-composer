package io.github.skyglass.ddc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.skyglass.ddc.database.spi.JdbcProviderSession;
import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.ResultRows;
import io.github.skyglass.ddc.database.spi.StatementResult;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;

/**
 * An autocommit session's large result on the shared PostgreSQL container (ADR-35): the driver reads it with a cursor in
 * an implicit transaction, chunk by chunk, and a statement that runs only outside a transaction block still runs.
 */
class AutocommitCursorReadIT {
    private Connection observer;
    private JdbcProviderSession session;

    @BeforeEach
    void open() throws SQLException {
        this.observer = connect();
        this.session = new JdbcProviderSession(connect());
    }

    @AfterEach
    void close() throws SQLException {
        this.session.close();
        this.observer.close();
    }

    // [itest -> dsn~autocommit-results-stream-with-a-cursor~1]
    @Test
    void readsALargeAutocommitResultWithACursorAndCommitsAtItsEnd() throws Exception {
        final long backend = (Integer) only("SELECT pg_backend_pid()");
        try (ResultRows rows = rows("SELECT g FROM generate_series(1, 100000) g")) {
            assertThat(rows.fetch(10)).hasSize(10);
            assertThat(state(backend)).as("the cursor waits in its implicit transaction").isEqualTo(
                    "idle in transaction");
            long read = 10;
            List<List<Object>> chunk;
            do {
                chunk = rows.fetch(10_000);
                read += chunk.size();
            } while (!chunk.isEmpty());
            assertThat(read).isEqualTo(100_000);
            assertThat(state(backend)).as("the end of the rows commits it").isEqualTo("idle");
        }
    }

    @Test
    void runsAStatementThatRefusesATransactionBlockInAutocommit() throws ProviderException {
        final String database = "cursor_" + UUID.randomUUID().toString().replace("-", "").toLowerCase(Locale.ROOT);
        assertThat(this.session.execute("CREATE DATABASE " + database)).isEqualTo(new StatementResult.UpdateCount(0));
        assertThat(this.session.execute("DROP DATABASE " + database)).isEqualTo(new StatementResult.UpdateCount(0));
    }

    private String state(final long backend) throws SQLException {
        try (Statement statement = this.observer.createStatement(); ResultSet result = statement.executeQuery(
                "SELECT state FROM pg_stat_activity WHERE pid = " + backend)) {
            result.next();
            return result.getString(1);
        }
    }

    private Object only(final String sql) throws ProviderException {
        try (ResultRows rows = rows(sql)) {
            return rows.fetch(1).getFirst().getFirst();
        }
    }

    private ResultRows rows(final String sql) throws ProviderException {
        return ((StatementResult.Rows) this.session.execute(sql)).rows();
    }

    private static Connection connect() throws SQLException {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        return DriverManager.getConnection("jdbc:postgresql://localhost:" + container.getMappedPort(
                PostgreSQLContainer.POSTGRESQL_PORT) + "/" + container.getDatabaseName() + "?sslmode=require",
                container.getUsername(), container.getPassword());
    }
}

package io.github.skyglass.ddc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

import io.github.skyglass.ddc.database.spi.AggregateTables;
import io.github.skyglass.ddc.database.spi.Column;
import io.github.skyglass.ddc.database.spi.ValueKind;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;

/**
 * The PostgreSQL dialect's migration on the shared PostgreSQL container (ADR-35): each test runs it in a schema of its
 * own, after the DBA fixture installed {@code btree_gist} (ADR-58).
 */
class PostgresqlDialectIT {
    private static final AggregateTables ACCOUNT = new AggregateTables("account",
            new Column("accountId", ValueKind.TEXT, 0, 0), List.of(new Column("balance", ValueKind.DECIMAL, 12, 2)));

    private final String schema = "dialect_" + UUID.randomUUID().toString().replace("-", "").toLowerCase(Locale.ROOT);
    private Connection connection;

    @BeforeEach
    void schemaOfItsOwn() throws SQLException {
        this.connection = connect(SharedTestDatabase.container().getDatabaseName());
        Dba.installBtreeGist(this.connection);
        execute("CREATE SCHEMA " + this.schema);
        execute("SET search_path TO " + this.schema + ", public");
    }

    @AfterEach
    void dropTheSchema() throws SQLException {
        execute("DROP SCHEMA " + this.schema + " CASCADE");
        this.connection.close();
    }

    // [itest -> dsn~event-table-layout~1]
    @Test
    void createsTheEventTableWithTwelveMonthlyPartitionsAndADefaultOne() throws SQLException {
        execute(new PostgresqlDialect().createTables(ACCOUNT));

        assertThat(single("SELECT count(*) FROM pg_inherits WHERE inhparent = '" + this.schema
                + ".account_event'::regclass")).isEqualTo(13);
        execute("INSERT INTO account_event (stream_id, version, event_type, event_version, payload) "
                + "VALUES ('a-1', 1, 'AccountOpened', 1, '{}')");
        execute("INSERT INTO account_event (stream_id, version, event_type, event_version, payload, recorded_at) "
                + "VALUES ('a-1', 2, 'MoneyDeposited', 1, '{}', now() + interval '20 years')");
        assertThat(single("SELECT count(*) FROM account_event_default")).isEqualTo(1);
        assertThat(single("SELECT count(DISTINCT global_position) FROM account_event")).isEqualTo(2);
    }

    // [itest -> dsn~database-plugins-behind-spi~1]
    @Test
    void keepsOneVersionPerStreamAndNoOverlappingStates() throws SQLException {
        execute(new PostgresqlDialect().createTables(ACCOUNT));

        execute("INSERT INTO account_stream VALUES ('a-1', 1)");
        assertThatThrownBy(() -> execute("INSERT INTO account_stream VALUES ('a-1', 1)"))
                .hasMessageContaining("account_stream_pkey");
        execute("INSERT INTO account_state VALUES ('a-1', 10.00, 1, tstzrange('2026-01-01', '2026-02-01'))");
        execute("INSERT INTO account_state VALUES ('a-1', 15.00, 2, tstzrange('2026-02-01', NULL))");
        assertThatThrownBy(() -> execute(
                "INSERT INTO account_state VALUES ('a-1', 20.00, 3, tstzrange('2026-03-01', NULL))"))
                .hasMessageContaining("conflicting key value violates exclusion constraint");
        execute("INSERT INTO account_idempotency (idempotency_key, stream_id, version) VALUES ('k-1', 'a-1', 1)");
        execute("INSERT INTO account_outbox (stream_id, version, event_type, event_version, channel, payload) "
                + "VALUES ('a-1', 1, 'AccountOpened', 1, 'ledger', '{}')");
        assertThat(single("SELECT count(*) FROM account_outbox WHERE published_at IS NULL")).isEqualTo(1);
    }

    /** DB-7: PostgreSQL refuses a unique constraint of a partitioned table without its partition key. */
    @Test
    void reproducesThatAPartitionedPrimaryKeyNeedsThePartitionKey() {
        assertThatThrownBy(() -> execute("CREATE TABLE db7 (stream_id text, version bigint, recorded_at timestamptz, "
                + "PRIMARY KEY (stream_id, version)) PARTITION BY RANGE (recorded_at)"))
                .hasMessageContaining("unique constraint on partitioned table must include all partitioning columns");
    }

    @Test
    void refusesADatabaseWithoutBtreeGistWithTheStatementForTheDba() throws SQLException {
        final String database = this.schema;
        execute("CREATE DATABASE " + database);
        try (Connection fresh = connect(database); Statement statement = fresh.createStatement()) {
            assertThatThrownBy(() -> statement.execute(new PostgresqlDialect().createTables(ACCOUNT)))
                    .hasMessageContaining("E-PG-1: ").hasMessageContaining("'CREATE EXTENSION btree_gist'");
        } finally {
            execute("DROP DATABASE " + database);
        }
    }

    private static Connection connect(final String database) throws SQLException {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        return DriverManager.getConnection(
                "jdbc:postgresql://localhost:" + container.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT) + "/"
                        + database + "?sslmode=require",
                container.getUsername(), container.getPassword());
    }

    private void execute(final String sql) throws SQLException {
        try (Statement statement = this.connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private long single(final String sql) throws SQLException {
        try (Statement statement = this.connection.createStatement(); ResultSet result = statement.executeQuery(sql)) {
            result.next();
            return result.getLong(1);
        }
    }

    /** The DBA's part of the setup: the extension the state tables need, created once per database. */
    private static final class Dba {
        private Dba() {
        }

        static void installBtreeGist(final Connection connection) throws SQLException {
            try (Statement statement = connection.createStatement()) {
                statement.execute("SELECT pg_advisory_lock(7006)");
                try {
                    statement.execute("CREATE EXTENSION IF NOT EXISTS btree_gist SCHEMA public");
                } finally {
                    statement.execute("SELECT pg_advisory_unlock(7006)");
                }
            }
        }
    }
}

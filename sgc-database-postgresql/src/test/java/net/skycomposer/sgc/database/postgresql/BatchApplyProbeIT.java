package net.skycomposer.sgc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.BatchUpdateException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.testsupport.SharedTestDatabase;

/**
 * What PostgreSQL and pgjdbc do with a failed statement, a failed JDBC batch, and a conflict inside a batched apply
 * (ADR-210), probed on the shared PostgreSQL container and kept as regression tests.
 */
class BatchApplyProbeIT {
    private final String schema = "apply_" + UUID.randomUUID().toString().replace("-", "").toLowerCase(Locale.ROOT);
    private Connection apply;

    @BeforeEach
    void schemaOfItsOwn() throws SQLException {
        this.apply = connect();
        try (Statement statement = this.apply.createStatement()) {
            statement.execute("CREATE SCHEMA " + this.schema);
            statement.execute("CREATE TABLE " + this.schema + ".transfer (id int PRIMARY KEY, amount int)");
        }
        this.apply.setAutoCommit(false);
    }

    @AfterEach
    void dropTheSchema() throws SQLException {
        this.apply.rollback();
        this.apply.setAutoCommit(true);
        try (Statement statement = this.apply.createStatement()) {
            statement.execute("DROP SCHEMA " + this.schema + " CASCADE");
        }
        this.apply.close();
    }

    // [itest -> dsn~batched-apply-isolates-a-failing-transaction~1]
    @Test
    void aFailedJdbcBatchDoesNotNameItsFailingStatementAndAbortsTheTransaction() throws SQLException {
        try (Statement statement = this.apply.createStatement()) {
            statement.addBatch(insert(1));
            statement.addBatch(insert(1));
            statement.addBatch(insert(3));

            assertThatThrownBy(statement::executeBatch).isInstanceOfSatisfying(BatchUpdateException.class,
                    failed -> {
                        assertThat(failed.getSQLState()).isEqualTo("23505");
                        assertThat(failed.getUpdateCounts()).containsOnly(Statement.EXECUTE_FAILED);
                    });
            assertThatThrownBy(() -> statement.execute("SELECT 1"))
                    .isInstanceOfSatisfying(SQLException.class, ignored -> assertThat(ignored.getSQLState())
                            .isEqualTo("25P02"));
        }
    }

    // [itest -> dsn~batched-apply-isolates-a-failing-transaction~1]
    @Test
    void aMembersSavepointKeepsTheMembersBeforeAFailedStatement() throws SQLException {
        try (Statement statement = this.apply.createStatement()) {
            statement.execute("SAVEPOINT member_1");
            statement.execute(insert(1));
            statement.execute("SAVEPOINT member_2");
            statement.execute(insert(2));
            assertThatThrownBy(() -> statement.execute(insert(1))).isInstanceOfSatisfying(SQLException.class,
                    failed -> assertThat(failed.getSQLState()).isEqualTo("23505"));

            statement.execute("ROLLBACK TO SAVEPOINT member_2");
            this.apply.commit();
        }

        assertThat(committedIds()).isEqualTo("1");
    }

    // [itest -> dsn~batched-apply-isolates-a-failing-transaction~1]
    @Test
    void aDeadlockAtALaterMemberCostsOnlyThatMember() throws Exception {
        try (Connection other = connect(); Statement setup = other.createStatement()) {
            setup.execute(insert(10));
            setup.execute(insert(20));
            other.setAutoCommit(false);
            setup.execute("SET deadlock_timeout = '10s'");
            try (Statement statement = this.apply.createStatement()) {
                statement.execute("SET deadlock_timeout = '100ms'");
                statement.execute("SAVEPOINT member_1");
                statement.execute(insert(1));
                statement.execute("SAVEPOINT member_2");
                statement.execute(update(10));
                setup.execute(update(20));
                final CompletableFuture<String> blocked = CompletableFuture.supplyAsync(() -> stateOf(statement,
                        update(20)));
                final CompletableFuture<String> waiting = CompletableFuture.supplyAsync(() -> stateOf(setup,
                        update(10)));

                assertThat(blocked.get(30, TimeUnit.SECONDS)).isEqualTo("40P01");
                statement.execute("ROLLBACK TO SAVEPOINT member_2");
                this.apply.commit();
                assertThat(waiting.get(30, TimeUnit.SECONDS)).isEqualTo("ok");
                other.rollback();
            }
        }

        assertThat(committedIds()).isEqualTo("1,10,20");
    }

    private String committedIds() throws SQLException {
        try (Connection reader = connect(); Statement statement = reader.createStatement();
                ResultSet ids = statement.executeQuery("SELECT string_agg(id::text, ',' ORDER BY id) FROM "
                        + this.schema + ".transfer")) {
            ids.next();
            return ids.getString(1);
        }
    }

    private static String stateOf(final Statement statement, final String sql) {
        try {
            statement.execute(sql);
            return "ok";
        } catch (final SQLException failed) {
            return failed.getSQLState();
        }
    }

    private String insert(final int id) {
        return "INSERT INTO " + this.schema + ".transfer VALUES (" + id + ", 0)";
    }

    private String update(final int id) {
        return "UPDATE " + this.schema + ".transfer SET amount = amount + 1 WHERE id = " + id;
    }

    private static Connection connect() throws SQLException {
        final var database = SharedTestDatabase.container();
        return DriverManager.getConnection(database.getJdbcUrl(), database.getUsername(), database.getPassword());
    }
}

package io.github.skyglass.ddc.database.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.sql.DriverManager;
import java.sql.JDBCType;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The JDBC provider session on an in-memory database: statements, results, metadata, and errors as the driver gives them. */
class JdbcProviderSessionTest {
    private final AtomicBoolean released = new AtomicBoolean();
    private JdbcProviderSession session;

    @BeforeEach
    void open() throws Exception {
        this.session = new JdbcProviderSession(DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID()),
                () -> this.released.set(true));
        this.session.execute("CREATE TABLE account (id INTEGER PRIMARY KEY, owner VARCHAR(20) NOT NULL)");
    }

    @AfterEach
    void close() {
        this.session.close();
    }

    @Test
    void returnsAnUpdateCountOrRowsInChunks() throws ProviderException {
        assertThat(this.session.execute("INSERT INTO account VALUES (1, 'ben'), (2, 'ada'), (3, 'eve')"))
                .isEqualTo(new StatementResult.UpdateCount(3));
        try (ResultRows rows = rows("SELECT id, owner FROM account ORDER BY id")) {
            assertThat(rows.columns()).containsExactly(
                    new ResultColumn("ID", JDBCType.INTEGER, "INTEGER", 32, 0, false),
                    new ResultColumn("OWNER", JDBCType.VARCHAR, "CHARACTER VARYING", 20, 0, false));
            assertThat(rows.fetch(2)).containsExactly(List.of(1, "ben"), List.of(2, "ada"));
            assertThat(rows.fetch(2)).containsExactly(List.of(3, "eve"));
            assertThat(rows.fetch(2)).isEmpty();
            assertThat(rows.fetch(2)).isEmpty();
        }
    }

    @Test
    void preparesAndRunsWithParametersAndInBatches() throws ProviderException {
        try (ProviderSession.PreparedStatement insert = this.session.prepare("INSERT INTO account VALUES (?, ?)")) {
            assertThat(insert.execute(List.of(1, "ben"))).isEqualTo(new StatementResult.UpdateCount(1));
            assertThat(insert.executeBatch(List.of(List.of(2, "ada"), List.of(3, "eve")))).containsExactly(1, 1);
        }
        try (ProviderSession.PreparedStatement select = this.session.prepare("SELECT owner FROM account WHERE id = ?")) {
            final ResultRows rows = ((StatementResult.Rows) select.execute(List.of(3))).rows();
            assertThat(rows.fetch(5)).containsExactly(List.of("eve"));
            rows.close();
        }
    }

    @Test
    void runsABatchAndKeepsTheDatabasesErrors() {
        final ProviderException refusal = catchThrowableOfType(ProviderException.class,
                () -> this.session.executeBatch(List.of("INSERT INTO account VALUES (1, 'ben')",
                        "INSERT INTO account VALUES (1, 'ada')")));
        assertThat(refusal.sqlState()).isEqualTo("23505");
        assertThat(refusal.getCause()).isInstanceOf(SQLException.class);
        assertThat(catchThrowableOfType(ProviderException.class, () -> this.session.execute("SELECT * FROM nothing"))
                .sqlState()).isEqualTo("42S02");
        assertThat(catchThrowableOfType(ProviderException.class, () -> this.session.prepare("SELECT FROM WHERE"))
                .sqlState()).startsWith("42");
    }

    @Test
    void commitsRollsBackAndAnswersMetadata() throws ProviderException {
        this.session.setAutocommit(false);
        assertThat(this.session.executeBatch(List.of("INSERT INTO account VALUES (1, 'ben')"))).containsExactly(1);
        this.session.commit();
        this.session.execute("INSERT INTO account VALUES (2, 'ada')");
        this.session.rollback();
        this.session.setAutocommit(true);
        try (ResultRows rows = rows("SELECT COUNT(*) FROM account")) {
            assertThat(rows.fetch(1)).containsExactly(List.of(1L));
        }
        assertThat(fetchAll(new MetadataQuery.Schemas(null, "PUBLIC"))).hasSize(1);
        assertThat(fetchAll(new MetadataQuery.Tables(null, "PUBLIC", "ACCOUNT", List.of("TABLE")))).hasSize(1);
        assertThat(fetchAll(new MetadataQuery.Tables(null, "PUBLIC", "ACCOUNT", List.of()))).hasSize(1);
        assertThat(fetchAll(new MetadataQuery.Columns(null, "PUBLIC", "ACCOUNT", null))).hasSize(2);
        assertThat(fetchAll(new MetadataQuery.PrimaryKeys(null, "PUBLIC", "ACCOUNT"))).hasSize(1);
        assertThat(fetchAll(new MetadataQuery.Types())).isNotEmpty();
    }

    @Test
    void cancelsNothingWhenIdleAndReleasesOnceClosed() {
        this.session.cancel();
        this.session.close();
        assertThat(this.released).isTrue();
        assertThat(catchThrowableOfType(ProviderException.class, () -> this.session.commit()).sqlState())
                .isNotEmpty();
        assertThat(catchThrowableOfType(ProviderException.class, () -> this.session.rollback())).isNotNull();
        assertThat(catchThrowableOfType(ProviderException.class, () -> this.session.setAutocommit(false)))
                .isNotNull();
        assertThat(catchThrowableOfType(ProviderException.class,
                () -> this.session.metadata(new MetadataQuery.Types()))).isNotNull();
        assertThat(catchThrowableOfType(ProviderException.class, () -> this.session.execute("SELECT 1")))
                .isNotNull();
        this.session.close();
    }

    @Test
    void mapsAnUnknownTypeCodeToOther() throws ProviderException {
        try (ResultRows rows = rows("SELECT CAST(NULL AS GEOMETRY) AS shape")) {
            assertThat(rows.columns().getFirst().type()).isIn(JDBCType.OTHER, JDBCType.BINARY, JDBCType.VARBINARY);
        }
    }

    private List<List<Object>> fetchAll(final MetadataQuery query) throws ProviderException {
        try (ResultRows rows = this.session.metadata(query)) {
            return rows.fetch(1_000);
        }
    }

    private ResultRows rows(final String query) throws ProviderException {
        return ((StatementResult.Rows) this.session.execute(query)).rows();
    }
}

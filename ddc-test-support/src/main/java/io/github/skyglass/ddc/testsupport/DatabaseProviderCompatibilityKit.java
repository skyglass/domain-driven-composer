package io.github.skyglass.ddc.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.DatabaseProvider;
import io.github.skyglass.ddc.database.spi.GuardedProviderSession;
import io.github.skyglass.ddc.database.spi.LoginCredentials;
import io.github.skyglass.ddc.database.spi.MetadataQuery;
import io.github.skyglass.ddc.database.spi.ProviderCapability;
import io.github.skyglass.ddc.database.spi.ProviderEndpoint;
import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.ResultColumn;
import io.github.skyglass.ddc.database.spi.ResultRows;
import io.github.skyglass.ddc.database.spi.StatementResult;

/**
 * The contract every database provider passes (ADR-98, ADR-151): a provider's test extends the kit, names its
 * database, a login, and the few statements that differ between databases, and runs every test of the kit. The tests
 * use only standard SQL on a table of their own, which they drop afterwards.
 */
public abstract class DatabaseProviderCompatibilityKit {
    private static final String INSERT_INTO = "INSERT INTO ";
    private static final String COUNT_FROM = "SELECT COUNT(*) FROM ";
    private final List<ProviderSession> opened = new ArrayList<>();
    private String table;

    /** @return the provider under test */
    protected abstract DatabaseProvider provider();

    /** @return where its database is */
    protected abstract ProviderEndpoint endpoint();

    /** @return a login whose role may create a table in its default schema */
    protected abstract LoginCredentials login();

    /** @return the same role with a wrong password or token */
    protected abstract LoginCredentials wrongLogin();

    /** @return a query of one row and one column: the role the session is logged in as */
    protected abstract String currentRoleQuery();

    /** @return a statement that runs for at least 30 seconds unless it is cancelled */
    protected abstract String longStatement();

    /** @return a query of one row and one column that names the session's database connection */
    protected abstract String connectionQuery();

    /** Opens a session and creates the test's own table. */
    @BeforeEach
    void createTheTable() throws ProviderException {
        this.table = "kit_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        update(open(), "CREATE TABLE " + this.table + " (id INTEGER PRIMARY KEY, name VARCHAR(40))");
    }

    /** Drops the table and closes every session. */
    @AfterEach
    void dropTheTable() throws ProviderException {
        update(open(), "DROP TABLE " + this.table);
        this.opened.forEach(ProviderSession::close);
    }

    @Test
    void namesItselfAndItsCapabilities() {
        assertThat(provider().name()).matches("[a-z][a-z0-9+.-]*");
        assertThat(provider().capabilities()).contains(ProviderCapability.PASSWORD_LOGIN);
    }

    @Test
    void opensASessionWithTheClientsOwnLogin() throws ProviderException {
        assertThat(single(open(), currentRoleQuery())).isEqualTo(login().user());
    }

    @Test
    void refusesAWrongLoginWithTheDatabasesError() {
        final ProviderException refusal = catchThrowableOfType(ProviderException.class,
                () -> provider().open(endpoint(), wrongLogin()));
        assertThat(refusal.sqlState()).isNotEmpty();
        assertThat(refusal.getMessage()).doesNotContain(secret(wrongLogin()));
    }

    @Test
    void keepsTheDatabasesErrorUnchanged() {
        final ProviderException refusal = catchThrowableOfType(ProviderException.class,
                () -> open().execute("SELECT * FROM kit_no_such_table"));
        assertThat(refusal.sqlState()).startsWith("42");
        assertThat(refusal.getMessage()).contains("kit_no_such_table");
    }

    @Test
    void fetchesALargeResultInChunks() throws ProviderException {
        final ProviderSession session = open();
        final ProviderSession.PreparedStatement insert = session.prepare(INSERT_INTO + this.table
                + " (id, name) VALUES (?, ?)");
        final List<List<Object>> rows = new ArrayList<>();
        for (int id = 1; id <= 25; id++) {
            rows.add(List.of(id, "name " + id));
        }
        assertThat(insert.executeBatch(rows)).hasSize(25).containsOnly(1L);
        insert.close();
        try (ResultRows result = rows(session, "SELECT id, name FROM " + this.table + " ORDER BY id")) {
            assertThat(result.columns()).extracting(ResultColumn::type).containsExactly("INTEGER", "VARCHAR");
            assertThat(result.fetch(10)).hasSize(10).first().isEqualTo(List.of(1, "name 1"));
            assertThat(result.fetch(10)).hasSize(10);
            assertThat(result.fetch(10)).hasSize(5).last().isEqualTo(List.of(25, "name 25"));
            assertThat(result.fetch(10)).isEmpty();
        }
    }

    // [itest -> dsn~autocommit-results-stream-with-a-cursor~1]
    @Test
    void keepsAnOpenAutocommitResultReadableAndCommitsTheNextStatement() throws ProviderException {
        final ProviderSession session = open();
        update(session, INSERT_INTO + this.table + " VALUES (1, 'a'), (2, 'b'), (3, 'c')");
        try (ResultRows result = rows(session, "SELECT id FROM " + this.table + " ORDER BY id")) {
            assertThat(result.fetch(1)).containsExactly(List.of(1));
            update(session, INSERT_INTO + this.table + " VALUES (4, 'd')");
            assertThat(result.fetch(10)).containsExactly(List.of(2), List.of(3));
        }
        assertThat(single(open(), COUNT_FROM + this.table)).as("autocommit committed the insert").isEqualTo(4L);
    }

    @Test
    void runsABatchOfStatements() throws ProviderException {
        assertThat(open().executeBatch(List.of(INSERT_INTO + this.table + " VALUES (1, 'a')",
                INSERT_INTO + this.table + " VALUES (2, 'b')", "DELETE FROM " + this.table + " WHERE id = 1")))
                .containsExactly(1, 1, 1);
        assertThat(single(open(), COUNT_FROM + this.table)).isEqualTo(1L);
    }

    @Test
    void commitsAndRollsBack() throws ProviderException {
        final ProviderSession session = open();
        session.setAutocommit(false);
        update(session, INSERT_INTO + this.table + " VALUES (1, 'kept')");
        session.commit();
        update(session, INSERT_INTO + this.table + " VALUES (2, 'undone')");
        session.rollback();
        session.setAutocommit(true);
        assertThat(single(open(), COUNT_FROM + this.table)).isEqualTo(1L);
    }

    @Test
    void answersQuestionsAboutTheDatabasesStructure() throws ProviderException {
        try (ResultRows tables = open().metadata(new MetadataQuery.Tables(null, null, this.table, List.of()))) {
            assertThat(tables.fetch(10)).hasSize(1);
        }
        try (ResultRows columns = open().metadata(new MetadataQuery.Columns(null, null, this.table, null))) {
            assertThat(columns.columns()).extracting(ResultColumn::label).contains("COLUMN_NAME", "DATA_TYPE");
            assertThat(columns.fetch(10)).hasSize(2);
        }
        try (ResultRows keys = open().metadata(new MetadataQuery.PrimaryKeys(null, null, this.table))) {
            assertThat(keys.fetch(10)).hasSize(1);
        }
        try (ResultRows types = open().metadata(new MetadataQuery.Types())) {
            assertThat(types.fetch(1_000)).isNotEmpty();
        }
    }

    @Test
    void cancelsARunningStatementFromAnotherThread()
            throws ProviderException, InterruptedException, ExecutionException, TimeoutException {
        final ProviderSession session = open();
        final CompletableFuture<ProviderException> running = CompletableFuture.supplyAsync(() -> catchThrowableOfType(
                ProviderException.class, () -> session.execute(longStatement())));
        final long start = System.nanoTime();
        while (!running.isDone() && System.nanoTime() - start < Duration.ofSeconds(10).toNanos()) {
            session.cancel();
            TimeUnit.MILLISECONDS.sleep(200);
        }
        assertThat(running.get(10, TimeUnit.SECONDS)).isNotNull();
        assertThat(single(session, currentRoleQuery())).isEqualTo(login().user());
    }

    @Test
    void sharesOneConnectionBetweenTransactionsWhereItSaysSo() throws ProviderException {
        Assumptions.assumeTrue(provider().sharesConnectionsBetweenTransactions(),
                "the provider gives each session its own connection");
        final ProviderSession first = open();
        final ProviderSession second = open();
        first.setAutocommit(false);
        update(first, INSERT_INTO + this.table + " VALUES (1, 'first')");
        first.commit();
        second.setAutocommit(false);
        update(second, INSERT_INTO + this.table + " VALUES (2, 'second')");
        second.commit();
        first.setAutocommit(true);
        second.setAutocommit(true);
        assertThat(single(first, connectionQuery())).isEqualTo(single(second, connectionQuery()));
        assertThat(single(second, COUNT_FROM + this.table)).isEqualTo(2L);
    }

    @Test
    void endsOnlyItsOwnSessionWhenTheProviderFails() throws ProviderException {
        try (GuardedProviderSession failing = new GuardedProviderSession(provider().name(), new Failing(open()))) {
            endsOnlyTheFailingSession(failing);
        }
    }

    private void endsOnlyTheFailingSession(final GuardedProviderSession failing) throws ProviderException {
        final GuardedProviderSession other = new GuardedProviderSession(provider().name(), open());
        final ProviderException refusal = catchThrowableOfType(ProviderException.class,
                () -> failing.execute("SELECT 1"));
        assertThat(refusal.sqlState()).isEqualTo(GuardedProviderSession.SESSION_ENDED);
        assertThat(refusal.getMessage()).contains(provider().name(), "failed, and its session ended");
        assertThat(failing.ended()).isTrue();
        assertThat(catchThrowableOfType(ProviderException.class, () -> failing.execute("SELECT 1")).getMessage())
                .contains("the session has ended");
        assertThat(single(other, currentRoleQuery())).isEqualTo(login().user());
    }

    /** @return a new session with the kit's login, closed after the test */
    protected final ProviderSession open() throws ProviderException {
        final ProviderSession session = provider().open(endpoint(), login());
        this.opened.add(session);
        return session;
    }

    private static Object single(final ProviderSession session, final String query) throws ProviderException {
        try (ResultRows rows = rows(session, query)) {
            final Object value = rows.fetch(2).getFirst().getFirst();
            return value instanceof Integer || value instanceof Long || value instanceof Short
                    ? Long.valueOf(((Number) value).longValue()) : value;
        }
    }

    private static String secret(final LoginCredentials login) {
        return switch (login) {
            case LoginCredentials.Password password -> String.valueOf(password.password().value());
            case LoginCredentials.Token token -> token.token().value();
        };
    }

    private static ResultRows rows(final ProviderSession session, final String query) throws ProviderException {
        return ((StatementResult.Rows) session.execute(query)).rows();
    }

    private static void update(final ProviderSession session, final String statement) throws ProviderException {
        assertThat(session.execute(statement)).isInstanceOf(StatementResult.UpdateCount.class);
    }

    /** A session whose provider throws an unchecked exception, as a provider with a bug would. */
    private record Failing(ProviderSession session) implements ProviderSession {
        @Override
        public StatementResult execute(final String sql) {
            throw new IllegalStateException("a bug in the provider");
        }

        @Override
        public long[] executeBatch(final List<String> statements) {
            throw new IllegalStateException("a bug in the provider");
        }

        @Override
        public PreparedStatement prepare(final String sql) {
            throw new IllegalStateException("a bug in the provider");
        }

        @Override
        public ResultRows metadata(final MetadataQuery query) {
            throw new IllegalStateException("a bug in the provider");
        }

        @Override
        public void setAutocommit(final boolean autocommit) {
            throw new IllegalStateException("a bug in the provider");
        }

        @Override
        public void commit() {
            throw new IllegalStateException("a bug in the provider");
        }

        @Override
        public void rollback() {
            throw new IllegalStateException("a bug in the provider");
        }

        @Override
        public void cancel() {
            this.session.cancel();
        }

        @Override
        public void close() {
            this.session.close();
        }
    }
}

package net.skycomposer.sgc.gateway.bdd.logapply.applybufferedwritesinbatches.bufferedbatchapplier;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import net.skycomposer.sgc.gateway.bdd.statementintake.TellerDatabase;
import net.skycomposer.sgc.testsupport.SharedTestDatabase;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.search.Search;

/**
 * The teller's asynchronous deposits for {@code buffered-batch-applier}, sent in one session that stays open until
 * the scenario ends, and what the gateway's meters show of the apply batches that wrote them.
 */
final class BufferedBatchApplierUseCaseFixture {
    private static final String REWIND_BANK = "rewind-bank";
    private static final String BATCHES = "sgc.buffer.apply.batch.transactions";

    private final TellerDatabase teller;
    private final MeterRegistry registry;
    private final List<Integer> sent = new ArrayList<>();
    private Connection session;
    private long batchesBefore;
    private Connection applyHold;

    BufferedBatchApplierUseCaseFixture(final TellerDatabase teller, final MeterRegistry registry) {
        this.teller = teller;
        this.registry = registry;
    }

    /** Sends one asynchronous deposit per key, each its own transaction, in the order given. */
    void deposit(final List<Integer> ids) throws SQLException {
        this.batchesBefore = batches();
        try (Statement statement = session().createStatement()) {
            for (final int id : ids) {
                statement.execute("/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (" + id
                        + ", 10)");
                this.sent.add(id);
            }
        }
    }

    /**
     * Sends one asynchronous statement in the teller's session.
     *
     * @param sql the statement, without its marker
     */
    void send(final String sql) throws SQLException {
        try (Statement statement = session().createStatement()) {
            statement.execute(sql);
        }
    }

    void sendAsynchronously(final String sql) throws SQLException {
        try (Statement statement = session().createStatement()) {
            statement.execute("/* sgc: async */ " + sql);
        }
    }

    /**
     * Holds the apply of every buffered schema: the DBA locks the apply login's position table, so the applier waits
     * at it until {@link #resumeTheApply()}.
     */
    void holdTheApply() throws SQLException {
        this.applyHold = SharedTestDatabase.asDba();
        this.applyHold.setAutoCommit(false);
        try (Statement lock = this.applyHold.createStatement()) {
            lock.execute("LOCK TABLE " + net.skycomposer.sgc.gateway.TestProtocolConnector.APPLY_USER
                    + ".apply_position IN EXCLUSIVE MODE");
        }
    }

    /** Lets the applier go on. */
    void resumeTheApply() throws SQLException {
        if (this.applyHold != null) {
            this.applyHold.rollback();
            this.applyHold.close();
            this.applyHold = null;
        }
    }

    /**
     * The DBA adds a table to the teller's schema {@code transfers} and grants its writes to the teller by the user
     * guide's setup, after the apply login got its grants on the tables that existed then.
     *
     * @param table the table, with its schema
     */
    static void addTableForTheTellerOnly(final String table) throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba(); Statement statement = dba.createStatement()) {
            statement.execute("CREATE TABLE " + table + " (id integer PRIMARY KEY, amount numeric NOT NULL)");
        }
        SharedTestDatabase.applySetup("client-writes", java.util.Map.of("SCHEMA", table.substring(0,
                table.indexOf('.')), "ROLE", TellerDatabase.ROLE));
    }

    List<Integer> sent() {
        return List.copyOf(this.sent);
    }

    /** @return the apply batches the gateway committed since the deposits were sent */
    long batchesSinceSent() {
        return batches() - this.batchesBefore;
    }

    /** @return the notices of the teller's next statement in the same session */
    List<String> noticesOfTheNextStatement() throws SQLException {
        final List<String> notices = new ArrayList<>();
        try (Statement statement = session().createStatement()) {
            statement.execute("SELECT 1");
            for (SQLWarning warning = statement.getWarnings(); warning != null; warning = warning.getNextWarning()) {
                notices.add(warning.getMessage());
            }
        }
        return notices;
    }

    /**
     * @param table the table, with its schema
     * @param ids   the keys of its rows, in the order they were sent
     * @return the ID of the database transaction that wrote each row, in the same order; a later apply batch has a
     *         later one, and one batch writes its rows in one
     */
    static List<Long> applyingTransactions(final String table, final List<Integer> ids) throws SQLException {
        final List<Long> transactions = new ArrayList<>();
        try (Connection dba = SharedTestDatabase.asDba();
                java.sql.PreparedStatement writer = dba.prepareStatement("SELECT xmin::text::bigint FROM " + table
                        + " WHERE id = ?")) {
            for (final int id : ids) {
                writer.setInt(1, id);
                try (java.sql.ResultSet result = writer.executeQuery()) {
                    result.next();
                    transactions.add(result.getLong(1));
                }
            }
        }
        return transactions;
    }

    /**
     * @param id the deposit's key
     * @return the SQLSTATE of the deposit's dead letter in the apply schema, empty while it has none
     */
    static java.util.Optional<String> deadLetterState(final int id) throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba();
                java.sql.PreparedStatement letter = dba.prepareStatement("SELECT sqlstate FROM "
                        + net.skycomposer.sgc.gateway.TestProtocolConnector.APPLY_USER + ".dead_letter WHERE "
                        + "writes -> 0 ->> 'sql' LIKE ?")) {
            letter.setString(1, "%VALUES (" + id + ",%");
            try (java.sql.ResultSet result = letter.executeQuery()) {
                return result.next() ? java.util.Optional.of(result.getString(1)) : java.util.Optional.empty();
            }
        }
    }

    /**
     * The DBA records who writes each new row of the table: the role a statement acts as and the login of its session,
     * which differ after a SET ROLE.
     *
     * @param table the table, with its schema
     */
    static void recordWhoWrites(final String table) throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba(); Statement statement = dba.createStatement()) {
            // defaults are evaluated as the role that inserts, so they need no grant of their own
            statement.execute("ALTER TABLE " + table + " ADD COLUMN acting name DEFAULT current_user, "
                    + "ADD COLUMN logged_in name DEFAULT session_user");
        }
    }

    /**
     * @param table the table, with its schema, whose writers {@link #recordWhoWrites(String)} records
     * @param id    the row's key
     * @return the acting role and the session's login that wrote the row, empty while nobody did
     */
    static List<String> writerOf(final String table, final int id) throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba();
                java.sql.PreparedStatement writer = dba.prepareStatement("SELECT acting, logged_in FROM " + table
                        + " WHERE id = ?")) {
            writer.setInt(1, id);
            try (java.sql.ResultSet result = writer.executeQuery()) {
                return result.next() ? List.of(result.getString(1), result.getString(2)) : List.of();
            }
        }
    }

    /** The DBA writes a row directly, outside the gateway. */
    static void insertDirectly(final int id, final String table) throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba(); Statement statement = dba.createStatement()) {
            statement.execute("INSERT INTO " + table + " (id, amount) VALUES (" + id + ", 1)");
        }
    }

    void close() throws SQLException {
        resumeTheApply();
        if (this.session != null) {
            this.session.close();
            this.session = null;
        }
    }

    private Connection session() throws SQLException {
        if (this.session == null) {
            this.session = this.teller.throughTheGateway(REWIND_BANK, "");
        }
        return this.session;
    }

    private long batches() {
        return Search.in(this.registry).name(BATCHES).summaries().stream().mapToLong(DistributionSummary::count)
                .sum();
    }
}

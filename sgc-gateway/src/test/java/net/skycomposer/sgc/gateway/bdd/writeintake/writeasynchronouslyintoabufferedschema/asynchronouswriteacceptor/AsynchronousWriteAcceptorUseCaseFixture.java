package net.skycomposer.sgc.gateway.bdd.writeintake.writeasynchronouslyintoabufferedschema.asynchronouswriteacceptor;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Statement;
import java.sql.Types;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.skycomposer.sgc.database.spi.SchemaGrants;
import net.skycomposer.sgc.gateway.InstanceGroupEntryApplier;
import net.skycomposer.sgc.gateway.access.application.port.GrantCatalog;
import net.skycomposer.sgc.gateway.access.application.port.GrantSnapshots;
import net.skycomposer.sgc.gateway.TestProtocolConnector;
import net.skycomposer.sgc.storage.ObjectStorage;
import net.skycomposer.sgc.gateway.bdd.statementintake.TellerDatabase;
import net.skycomposer.sgc.testsupport.SharedTestDatabase;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * The teller's session through the gateway for {@code asynchronous-write-acceptor}: what it sent, every answer it got
 * (row count, notices, refusal), and what PostgreSQL saw of the session; the session stays open until the scenario
 * ends, so that PostgreSQL can be asked about it.
 */
final class AsynchronousWriteAcceptorUseCaseFixture {
    private static final String REWIND_BANK = "rewind-bank";
    private static final String TRANSFERS = "transfers";
    private static final Pattern TRANSACTION_ID = Pattern.compile("transaction '([^']+)'");
    private static final String ACCEPTED = "sgc.buffer.accepted";
    private static final String READ_YOUR_WRITES_WAIT = "sgc.gateway.buffer.read-your-writes.wait";

    private final TellerDatabase teller;
    private final MeterRegistry registry;
    private final List<Answer> answers = new ArrayList<>();
    private Connection session;
    private Runnable giveThePrefixBack;
    private Connection applyHold;
    private boolean grantsChanged;
    private String rowSecurity;
    private String sent;
    private double acceptedBefore;
    private final java.time.Instant started = java.time.Instant.now();

    /**
     * One answer of the gateway: the row count, the notices, or the refusal, the first value of a query's rows, and
     * how long it took.
     */
    record Answer(int rowCount, List<String> notices, SQLException refusal, Optional<String> value, Duration took) {
        Answer(final int rowCount, final List<String> notices, final SQLException refusal) {
            this(rowCount, notices, refusal, Optional.empty(), Duration.ZERO);
        }

        Optional<String> transactionId() {
            return this.notices.stream().map(TRANSACTION_ID::matcher).filter(Matcher::find)
                    .map(matcher -> matcher.group(1)).findFirst();
        }
    }

    AsynchronousWriteAcceptorUseCaseFixture(final TellerDatabase teller, final MeterRegistry registry) {
        this.teller = teller;
        this.registry = registry;
    }

    /** Sends statements one after the other in the teller's session, in autocommit, and records each answer. */
    void send(final String... statements) throws SQLException {
        this.acceptedBefore = accepted();
        final Connection connection = session();
        for (final String sql : statements) {
            this.sent = sql;
            try (Statement statement = connection.createStatement()) {
                final long start = System.nanoTime();
                try {
                    final boolean rows = statement.execute(sql);
                    final Optional<String> value = rows ? firstValue(statement.getResultSet()) : Optional.empty();
                    this.answers.add(new Answer(statement.getUpdateCount(), notices(statement.getWarnings()), null,
                            value, Duration.ofNanos(System.nanoTime() - start)));
                } catch (final SQLException refusal) {
                    this.answers.add(new Answer(-1, List.of(), refusal));
                }
            }
        }
    }

    /** Sends statements in one transaction of the teller's session and commits it, recording each answer. */
    void sendInOneTransaction(final List<String> statements) throws SQLException {
        final Connection connection = session();
        connection.setAutoCommit(false);
        try {
            send(statements.toArray(String[]::new));
            if (this.answers.stream().anyMatch(answer -> answer.refusal() != null)) {
                connection.rollback();
            } else {
                connection.clearWarnings();
                connection.commit();
                this.answers.add(new Answer(0, notices(connection.getWarnings()), null));
            }
        } finally {
            connection.setAutoCommit(true);
        }
    }

    /** Prepares a statement and executes it with untyped parameter values, as a driver sends text values. */
    void prepareAndExecute(final String sql, final String... values) throws SQLException {
        this.acceptedBefore = accepted();
        this.sent = sql;
        try (PreparedStatement statement = session().prepareStatement(sql.replaceAll("\\$\\d+", "?"))) {
            for (int index = 0; index < values.length; index++) {
                statement.setObject(index + 1, values[index], Types.OTHER);
            }
            try {
                statement.execute();
                this.answers.add(new Answer(statement.getUpdateCount(), notices(statement.getWarnings()), null));
            } catch (final SQLException refusal) {
                this.answers.add(new Answer(-1, List.of(), refusal));
            }
        }
    }

    List<Answer> answers() {
        return List.copyOf(this.answers);
    }

    Answer last() {
        return this.answers.getLast();
    }

    String sent() {
        return this.sent;
    }

    /** @return how many asynchronous transactions the gateway accepted since the last statement sent */
    double acceptedSinceSent() {
        return accepted() - this.acceptedBefore;
    }

    /**
     * @param text a part of a statement's text
     * @return whether a PostgreSQL session of the teller ran a statement with the text, as {@code pg_stat_activity}
     *         shows the latest statement of each session
     */
    boolean postgresqlSawStatement(final String text) throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba(); PreparedStatement activity = dba.prepareStatement(
                "SELECT count(*) FROM pg_stat_activity WHERE usename = ? AND strpos(query, ?) > 0")) {
            activity.setString(1, TellerDatabase.ROLE);
            activity.setString(2, text);
            try (ResultSet result = activity.executeQuery()) {
                result.next();
                return result.getInt(1) > 0;
            }
        }
    }

    /**
     * @param key an idempotency key
     * @return the SQLSTATEs of the dead letters with the key since the scenario started, as the apply schema holds them
     */
    List<String> deadLetters(final String key) throws SQLException {
        final List<String> states = new ArrayList<>();
        try (Connection dba = SharedTestDatabase.asDba(); PreparedStatement letters = dba.prepareStatement(
                "SELECT sqlstate FROM " + TestProtocolConnector.APPLY_USER + ".dead_letter WHERE idempotency_key = ? "
                        + "AND failed_at >= ?")) {
            letters.setString(1, key);
            letters.setTimestamp(2, java.sql.Timestamp.from(this.started));
            try (ResultSet result = letters.executeQuery()) {
                while (result.next()) {
                    states.add(result.getString(1));
                }
            }
        }
        return states;
    }

    /** @return the rows of {@code SHOW GATEWAY SCHEMAS}: schema, mode, and reference */
    List<List<String>> gatewaySchemas() throws SQLException {
        final List<List<String>> rows = new ArrayList<>();
        try (Statement statement = session().createStatement();
                ResultSet result = statement.executeQuery("SHOW GATEWAY SCHEMAS")) {
            while (result.next()) {
                rows.add(List.of(result.getString("schema"), result.getString("mode"), result.getString("reference")));
            }
        }
        return rows;
    }

    /**
     * Holds the apply of every buffered schema: the DBA locks the apply login's position table, so the applier waits
     * at its fence until the scenario ends.
     */
    void holdTheApply() throws SQLException {
        if (!applyTablesExist()) {
            send("/* sgc: async */ INSERT INTO " + TRANSFERS + ".transfer (id, amount) VALUES (49999, 1)");
            org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(50))
                    .until(AsynchronousWriteAcceptorUseCaseFixture::applyTablesExist);
            this.answers.clear();
        }
        this.applyHold = SharedTestDatabase.asDba();
        this.applyHold.setAutoCommit(false);
        try (Statement lock = this.applyHold.createStatement()) {
            lock.execute("LOCK TABLE " + TestProtocolConnector.APPLY_USER + ".apply_position IN EXCLUSIVE MODE");
        }
    }

    /** @return whether the gateway's first apply created the apply login's position table, which a hold locks */
    private static boolean applyTablesExist() throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba(); Statement statement = dba.createStatement();
                ResultSet result = statement.executeQuery("SELECT to_regclass('" + TestProtocolConnector.APPLY_USER
                        + ".apply_position') IS NOT NULL")) {
            result.next();
            return result.getBoolean(1);
        }
    }

    /**
     * Writes asynchronous deposits into the schema until its backlog reaches the limit, then forgets their answers.
     *
     * @param schema the schema
     * @param limit  the backlog to reach
     */
    void fillTheBacklog(final String schema, final long limit) throws SQLException {
        for (int id = 50_000; backlog(schema) < limit; ++id) {
            send("/* sgc: async */ INSERT INTO " + schema + ".transfer (id, amount) VALUES (" + id + ", 1)");
            if (this.answers.getLast().refusal() != null) {
                throw this.answers.getLast().refusal();
            }
        }
        this.answers.clear();
    }

    private double backlog(final String schema) {
        final io.micrometer.core.instrument.Gauge gauge = this.registry.find("sgc.buffer.backlog").tag("schema", schema)
                .gauge();
        return gauge == null ? 0 : gauge.value();
    }

    /**
     * Writes another installation's ID into the write log's prefix and makes the gateway check its claim again; the
     * scenario's end gives the prefix back.
     */
    void letAnotherInstallationClaimThePrefix(final InstanceGroupEntryApplier installation,
            final ObjectStorage storage) {
        final String marker = "installation";
        final Optional<byte[]> ours = storage.read(marker);
        storage.delete(marker);
        storage.create(marker, "another-installation".getBytes(StandardCharsets.UTF_8));
        installation.restore(installation.snapshot());
        this.giveThePrefixBack = () -> {
            storage.delete(marker);
            ours.ifPresent(bytes -> storage.create(marker, bytes));
            installation.restore(installation.snapshot());
        };
    }

    /**
     * Changes the teller's grants on a table by a part of the user guide's setup; the scenario's end gives the teller
     * the usual grants back, and records them in the grant snapshot, so no later scenario decides from these.
     *
     * @param part   the part of the user guide's setup
     * @param values its placeholders
     */
    void changeTheGrants(final String part, final java.util.Map<String, String> values) throws SQLException {
        SharedTestDatabase.applySetup(part, values);
        this.grantsChanged = true;
    }

    /** Enables row-level security on a table, which the DBA owns; the scenario's end disables it again. */
    void enableRowLevelSecurity(final String table) throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba(); Statement statement = dba.createStatement()) {
            statement.execute("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY");
        }
        this.rowSecurity = table;
        this.grantsChanged = true;
    }

    /**
     * Records the grants of the schema {@code transfers} as the catalog shows them now, as the leader's refresh does,
     * and waits until this instance applied them.
     */
    void refreshTheGrantSnapshot(final GrantCatalog catalog, final GrantSnapshots snapshots) throws Exception {
        final SchemaGrants grants = catalog.read(REWIND_BANK, TRANSFERS).orElseThrow();
        snapshots.recordGrants(REWIND_BANK, grants, java.time.Instant.now());
        org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(10)).pollInterval(Duration.ofMillis(20))
                .until(() -> snapshots.snapshot(REWIND_BANK, TRANSFERS)
                        .filter(snapshot -> snapshot.grants().equals(grants)).isPresent());
    }

    /** Gives the teller the usual grants back, when the scenario changed them, and records them. */
    void restoreTheGrants(final GrantCatalog catalog, final GrantSnapshots snapshots) throws Exception {
        if (!this.grantsChanged) {
            return;
        }
        this.grantsChanged = false;
        if (this.rowSecurity != null) {
            try (Connection dba = SharedTestDatabase.asDba(); Statement statement = dba.createStatement()) {
                statement.execute("ALTER TABLE " + this.rowSecurity + " DISABLE ROW LEVEL SECURITY");
            }
            this.rowSecurity = null;
        }
        SharedTestDatabase.applySetup("client-writes", java.util.Map.of("SCHEMA", TRANSFERS, "ROLE",
                TellerDatabase.ROLE));
        refreshTheGrantSnapshot(catalog, snapshots);
    }

    /** Releases the apply that {@link #holdTheApply()} held. */
    void releaseTheApply() throws SQLException {
        if (this.applyHold != null) {
            this.applyHold.rollback();
            this.applyHold.close();
            this.applyHold = null;
        }
    }

    void close() throws SQLException {
        if (this.giveThePrefixBack != null) {
            this.giveThePrefixBack.run();
            this.giveThePrefixBack = null;
        }
        if (this.applyHold != null) {
            this.applyHold.rollback();
            this.applyHold.close();
            this.applyHold = null;
        }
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

    private double accepted() {
        final Counter counter = this.registry.find(ACCEPTED).counter();
        return counter == null ? 0 : counter.count();
    }

    private static Optional<String> firstValue(final ResultSet rows) throws SQLException {
        try (rows) {
            return rows.next() ? Optional.ofNullable(rows.getString(1)) : Optional.empty();
        }
    }

    /** @return how many waits for a session's own asynchronous writes ended at the timeout */
    long lateWaits() {
        final io.micrometer.core.instrument.Timer timer = this.registry.find(READ_YOUR_WRITES_WAIT)
                .tag("outcome", "late").timer();
        return timer == null ? 0 : timer.count();
    }

    private static List<String> notices(final SQLWarning first) {
        final List<String> notices = new ArrayList<>();
        for (SQLWarning warning = first; warning != null; warning = warning.getNextWarning()) {
            notices.add(warning.getMessage());
        }
        return notices;
    }
}

package net.skycomposer.sgc.gateway.bdd.writeintake.writeasynchronouslyintoabufferedschema.asynchronousoutcomereporter;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.skycomposer.sgc.gateway.AsynchronousOutcomes;
import net.skycomposer.sgc.gateway.TestProtocolConnector;
import net.skycomposer.sgc.gateway.access.application.port.GrantCatalog;
import net.skycomposer.sgc.gateway.access.application.port.GrantSnapshots;
import net.skycomposer.sgc.gateway.bdd.statementintake.TellerDatabase;
import net.skycomposer.sgc.testsupport.SharedTestDatabase;

/**
 * The sessions of {@code asynchronous-outcome-reporter}: the teller writes asynchronously through the gateway and
 * remembers the transaction ID the gateway answered; the teller or the auditor asks for the outcome with
 * {@code SHOW GATEWAY OUTCOME} in a session of its own.
 */
final class AsynchronousOutcomeReporterUseCaseFixture {
    static final String AUDITOR = "auditor";
    private static final String REWIND_BANK = "rewind-bank";
    private static final Pattern TRANSACTION_ID = Pattern.compile("transaction '([^']+)'");

    private final TellerDatabase teller;
    private Connection writer;
    private String transactionId;

    /** One answer of {@code SHOW GATEWAY OUTCOME}: its rows by column, or its refusal, and how long it took. */
    record Answer(List<Map<String, String>> rows, SQLException refusal, Duration took) {
    }

    AsynchronousOutcomeReporterUseCaseFixture(final TellerDatabase teller) {
        this.teller = teller;
    }

    /** Writes statements in one transaction of the teller's session, or in autocommit when there is one. */
    void write(final List<String> statements) throws SQLException {
        final Connection connection = writer();
        final List<String> notices = new ArrayList<>();
        connection.setAutoCommit(statements.size() == 1);
        try {
            for (final String sql : statements) {
                try (Statement statement = connection.createStatement()) {
                    statement.execute(sql);
                    notices.addAll(notices(statement.getWarnings()));
                }
            }
            if (!connection.getAutoCommit()) {
                connection.clearWarnings();
                connection.commit();
                notices.addAll(notices(connection.getWarnings()));
            }
        } finally {
            connection.setAutoCommit(true);
        }
        this.transactionId = notices.stream().map(TRANSACTION_ID::matcher).filter(Matcher::find)
                .map(matcher -> matcher.group(1)).findFirst()
                .orElseThrow(() -> new AssertionError("no transaction ID in the notices " + notices));
    }

    String transactionId() {
        return this.transactionId;
    }

    /**
     * Asks for an outcome in a new session of the role.
     *
     * @param role the role that asks
     * @param sql  the statement
     * @return the answer
     */
    Answer ask(final String role, final String sql) throws SQLException {
        try (Connection session = this.teller.throughTheGateway(role, REWIND_BANK, "");
                Statement statement = session.createStatement()) {
            final long start = System.nanoTime();
            try (ResultSet result = statement.executeQuery(sql)) {
                final List<Map<String, String>> rows = new ArrayList<>();
                while (result.next()) {
                    final Map<String, String> row = new LinkedHashMap<>();
                    for (final String column : AsynchronousOutcomes.COLUMNS) {
                        row.put(column, result.getString(column));
                    }
                    rows.add(row);
                }
                return new Answer(rows, null, Duration.ofNanos(System.nanoTime() - start));
            } catch (final SQLException refusal) {
                return new Answer(List.of(), refusal, Duration.ofNanos(System.nanoTime() - start));
            }
        }
    }

    /**
     * Creates the auditor's login role, which the teller's cleanup drops after the schemas; with a table, it may also
     * read it.
     *
     * @param table the table it may read, or none
     */
    void createTheAuditor(final Optional<String> table) throws SQLException {
        this.teller.createLoginRole(AUDITOR);
        if (table.isPresent()) {
            SharedTestDatabase.applySetup("client-uses-schema", Map.of("SCHEMA",
                    table.get().substring(0, table.get().indexOf('.')), "ROLE", AUDITOR));
            SharedTestDatabase.applySetup("client-reads-table", Map.of("TABLE", table.get(), "ROLE", AUDITOR));
        }
    }

    /** @return whether the auditor may use the schema, as PostgreSQL decides */
    boolean auditorMayUse(final String schema) throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba(); Statement statement = dba.createStatement();
                ResultSet result = statement.executeQuery("SELECT has_schema_privilege('" + AUDITOR + "', '"
                        + schema + "', 'USAGE')")) {
            result.next();
            return result.getBoolean(1);
        }
    }

    /**
     * Creates the table with an ID, a balance, and a version, which the teller may write by the schema's default
     * privileges, lets the apply login write it, guards its version with the user guide's trigger, and records the
     * grants in the grant snapshot.
     */
    void createAVersionGuardedTable(final String table, final GrantCatalog catalog, final GrantSnapshots snapshots)
            throws Exception {
        final String schema = table.substring(0, table.indexOf('.'));
        asTheDba("CREATE TABLE " + table + " (id integer PRIMARY KEY, balance numeric NOT NULL, "
                + "version integer NOT NULL)");
        SharedTestDatabase.applySetup("apply-login-grants", Map.of("SCHEMA", schema, "ROLE",
                TestProtocolConnector.APPLY_USER));
        SharedTestDatabase.applySetup("version-guard", Map.of("SCHEMA", schema, "TABLE", table));
        final var grants = catalog.read(REWIND_BANK, schema).orElseThrow();
        snapshots.recordGrants(REWIND_BANK, grants, java.time.Instant.now());
        org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(10)).pollInterval(Duration.ofMillis(20))
                .until(() -> snapshots.snapshot(REWIND_BANK, schema)
                        .filter(snapshot -> snapshot.grants().equals(grants)).isPresent());
    }

    void insertAnAccount(final String table, final int id, final int version) throws SQLException {
        asTheDba("INSERT INTO " + table + " (id, balance, version) VALUES (" + id + ", 10, " + version + ")");
    }

    void close() throws SQLException {
        if (this.writer != null) {
            this.writer.close();
            this.writer = null;
        }
    }

    private Connection writer() throws SQLException {
        if (this.writer == null) {
            this.writer = this.teller.throughTheGateway(REWIND_BANK, "");
        }
        return this.writer;
    }

    private static void asTheDba(final String... statements) throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba(); Statement statement = dba.createStatement()) {
            for (final String sql : statements) {
                statement.execute(sql);
            }
        }
    }

    private static List<String> notices(final SQLWarning first) {
        final List<String> notices = new ArrayList<>();
        for (SQLWarning warning = first; warning != null; warning = warning.getNextWarning()) {
            notices.add(warning.getMessage());
        }
        return notices;
    }
}

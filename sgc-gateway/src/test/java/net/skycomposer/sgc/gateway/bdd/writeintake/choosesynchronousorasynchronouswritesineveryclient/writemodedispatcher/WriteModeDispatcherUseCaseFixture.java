package net.skycomposer.sgc.gateway.bdd.writeintake.choosesynchronousorasynchronouswritesineveryclient.writemodedispatcher;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import net.skycomposer.sgc.gateway.bdd.statementintake.TellerDatabase;

/**
 * Runs the teller's writes with the client the scenario names: Java with PostgreSQL's JDBC driver in this JVM, Python
 * with psycopg and Go with pgx in their containers, all through the gateway's protocol connector.
 */
final class WriteModeDispatcherUseCaseFixture {
    private static final String REWIND_BANK = "rewind-bank";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /**
     * What a client saw.
     *
     * @param rows    the row count of the write
     * @param notices the notices and warnings, in order
     * @param read    the ids the read after the commit found
     * @param error   the refusal, or {@code null}
     */
    record Answer(long rows, List<String> notices, List<Integer> read, String error) {
    }

    private final TellerDatabase teller;

    WriteModeDispatcherUseCaseFixture(final TellerDatabase teller) {
        this.teller = teller;
    }

    /**
     * @param client the scenario's client
     * @param sql    the write, in autocommit
     * @return what the client saw
     */
    Answer write(final String client, final String sql) throws SQLException {
        return switch (language(client)) {
            case "java" -> javaWrite(List.of(), sql);
            default -> parse(ClientContainers.run(language(client), this.teller.password(), List.of("write", sql)));
        };
    }

    /**
     * @param client the scenario's client
     * @param sql    the write, in a transaction that the client commits
     * @param id     the row the client reads afterwards in the same session
     * @return what the client saw
     */
    Answer commitThenRead(final String client, final String sql, final int id) throws SQLException {
        if (!"java".equals(language(client))) {
            return parse(ClientContainers.run(language(client), this.teller.password(), List.of("commit-then-read",
                    sql, String.valueOf(id))));
        }
        try (Connection session = this.teller.throughTheGateway(REWIND_BANK, "")) {
            session.setAutoCommit(false);
            final long rows;
            try (Statement statement = session.createStatement()) {
                rows = statement.executeUpdate(sql);
            }
            session.commit();
            final List<String> notices = notices(session.getWarnings());
            final List<Integer> read = new ArrayList<>();
            try (PreparedStatement query = session.prepareStatement("SELECT id FROM transfers.transfer WHERE id = ?")) {
                query.setInt(1, id);
                try (ResultSet found = query.executeQuery()) {
                    while (found.next()) {
                        read.add(found.getInt(1));
                    }
                }
            }
            session.commit();
            return new Answer(rows, notices, read, null);
        }
    }

    /**
     * @param settings the session settings, as {@code SET} statements, before the write
     * @param sql      the write, in autocommit
     * @return what the Java client saw
     */
    Answer javaWrite(final List<String> settings, final String sql) throws SQLException {
        try (Connection session = this.teller.throughTheGateway(REWIND_BANK, "");
                Statement statement = session.createStatement()) {
            for (final String setting : settings) {
                statement.execute(setting);
            }
            final long rows = statement.executeUpdate(sql);
            return new Answer(rows, notices(statement.getWarnings()), List.of(), null);
        } catch (final SQLException refusal) {
            return new Answer(-1, List.of(), List.of(), refusal.getSQLState() + ": " + refusal.getMessage());
        }
    }

    /**
     * @param client   the scenario's client
     * @param transfer the row of the example's synchronous write; its asynchronous one writes the next
     * @param key      the asynchronous write's idempotency key
     * @return the lines the user guide's example printed
     */
    List<String> example(final String client, final int transfer, final String key) throws SQLException {
        if (!"java".equals(language(client))) {
            return ClientContainers.example(language(client), this.teller.password(), transfer, key);
        }
        final java.io.ByteArrayOutputStream printed = new java.io.ByteArrayOutputStream();
        WriteModesExample.write(net.skycomposer.sgc.gateway.TestProtocolConnector.jdbcUrl(REWIND_BANK, ""),
                net.skycomposer.sgc.gateway.bdd.statementintake.TellerDatabase.ROLE, this.teller.password(), transfer,
                key, new java.io.PrintStream(printed, true, java.nio.charset.StandardCharsets.UTF_8));
        return printed.toString(java.nio.charset.StandardCharsets.UTF_8).lines().toList();
    }

    /**
     * @param producer      the producer's name
     * @param firstTransfer the row of the producer's first write; its next write writes the next row
     * @return the lines the user guide's producer example printed
     */
    List<String> producerExample(final String producer, final int firstTransfer) throws SQLException {
        final java.io.ByteArrayOutputStream printed = new java.io.ByteArrayOutputStream();
        ProducerResendExample.send(net.skycomposer.sgc.gateway.TestProtocolConnector.jdbcUrl(REWIND_BANK, ""),
                net.skycomposer.sgc.gateway.bdd.statementintake.TellerDatabase.ROLE, this.teller.password(), producer,
                firstTransfer, new java.io.PrintStream(printed, true, java.nio.charset.StandardCharsets.UTF_8));
        return printed.toString(java.nio.charset.StandardCharsets.UTF_8).lines().toList();
    }

    /**
     * @param key an idempotency key of the teller
     * @return the state that {@code SHOW GATEWAY OUTCOME} gives once it waited for the apply
     */
    String outcome(final String key) throws SQLException {
        try (Connection session = this.teller.throughTheGateway(REWIND_BANK, "");
                Statement statement = session.createStatement();
                ResultSet rows = statement.executeQuery("SHOW GATEWAY OUTCOME '" + key + "' WAIT '10 s'")) {
            return rows.next() ? rows.getString("state") : "none";
        }
    }

    static List<String> notices(final SQLWarning first) {
        final List<String> notices = new ArrayList<>();
        for (SQLWarning warning = first; warning != null; warning = warning.getNextWarning()) {
            notices.add(warning.getMessage());
        }
        return notices;
    }

    private static String language(final String client) {
        if (client.startsWith("Java")) {
            return "java";
        }
        if (client.startsWith("Python")) {
            return "python";
        }
        if (client.startsWith("Go")) {
            return "go";
        }
        throw new IllegalArgumentException("unknown client " + client);
    }

    private static Answer parse(final String line) {
        final JsonNode answer = JSON.readTree(line);
        final List<String> notices = new ArrayList<>();
        answer.path("notices").forEach(notice -> notices.add(notice.asString()));
        final List<Integer> read = new ArrayList<>();
        answer.path("read").forEach(id -> read.add(id.asInt()));
        return new Answer(answer.path("rows").asLong(-1), notices, read,
                answer.hasNonNull("error") ? answer.get("error").asString() : null);
    }
}

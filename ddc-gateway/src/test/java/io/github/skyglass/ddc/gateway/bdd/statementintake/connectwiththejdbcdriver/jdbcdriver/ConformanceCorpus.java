package io.github.skyglass.ddc.gateway.bdd.statementintake.connectwiththejdbcdriver.jdbcdriver;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

/**
 * The conformance corpus: reads of every common type, writes, prepared statements, batches, a large result in chunks,
 * transactions, metadata, errors, and a second statement while a result is open. It runs on any connection and writes
 * what the connection answers into a transcript, so that the transcripts of the database's own driver and of the JDBC
 * driver on the gateway can be compared line by line. A vendor's own type ({@link Types#OTHER}, such as {@code jsonb})
 * is compared by its type, type name, and text, because its Java class is the database driver's own.
 */
final class ConformanceCorpus {
    private final List<String> transcript = new ArrayList<>();

    /**
     * @param connection a connection of {@code bank-app}'s role, with autocommit on
     * @return what the connection answered
     * @throws SQLException when the connection fails outside a step that expects an error
     */
    static List<String> run(final Connection connection) throws SQLException {
        final ConformanceCorpus corpus = new ConformanceCorpus();
        corpus.reads(connection);
        corpus.writes(connection);
        corpus.prepared(connection);
        corpus.batches(connection);
        corpus.largeResult(connection);
        corpus.transactions(connection);
        corpus.metadata(connection);
        corpus.errors(connection);
        corpus.secondStatementWhileAResultIsOpen(connection);
        return corpus.transcript;
    }

    private void reads(final Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            query("types", statement.executeQuery("SELECT 1::int2 AS small, 2::int4 AS whole, 3::int8 AS big, "
                    + "1.50::numeric(5, 2) AS amount, 2.5::float8 AS rate, 1.25::float4 AS ratio, true AS yes, "
                    + "'text'::text AS words, 'abc'::varchar(3) AS code, 'x'::char(2) AS padded, "
                    + "DATE '2026-12-08' AS day, TIME '09:59:30' AS clock, TIMESTAMP '2026-12-08 09:59:30.25' AS at, "
                    + "TIMESTAMPTZ '2026-12-08 09:59:30.25+01' AS atz, TIMETZ '09:59:30+01' AS clocktz, "
                    + "'\\x010203'::bytea AS photo, '6f1c2b0e-0000-4000-8000-000000000001'::uuid AS key, "
                    + "ARRAY['a', 'b c'] AS tags, '{\"a\": 1}'::jsonb AS doc, NULL::int AS nothing"));
            query("table", statement.executeQuery("SELECT * FROM " + JdbcDriverDatabase.TABLE
                    + " ORDER BY account_id"));
        }
    }

    private void writes(final Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TEMP TABLE corpus (id integer PRIMARY KEY, note text, at date)");
            write("insert", statement.executeUpdate("INSERT INTO corpus VALUES (1, 'a', NULL), (2, 'b', NULL), "
                    + "(3, 'c', NULL)"));
            write("update", statement.executeUpdate("UPDATE corpus SET note = note || '!' WHERE id > 1"));
            write("delete", statement.executeUpdate("DELETE FROM corpus WHERE id = 3"));
            write("execute", statement.execute("SELECT 1") + " " + statement.getUpdateCount());
            write("execute update", statement.execute("UPDATE corpus SET note = 'z' WHERE id = 1") + " "
                    + statement.getUpdateCount());
        }
    }

    private void prepared(final Connection connection) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement("SELECT account_id, owner, balance FROM "
                + JdbcDriverDatabase.TABLE + " WHERE balance >= ? AND opened <= ? ORDER BY account_id")) {
            select.setBigDecimal(1, new BigDecimal("50"));
            select.setDate(2, Date.valueOf("2026-12-02"));
            query("prepared", select.executeQuery());
            select.setBigDecimal(1, BigDecimal.ZERO);
            select.setObject(2, java.time.LocalDate.of(2026, 12, 3));
            query("prepared again", select.executeQuery());
        }
        try (PreparedStatement insert = connection.prepareStatement("INSERT INTO corpus VALUES (?, ?, ?)")) {
            insert.setInt(1, 10);
            insert.setString(2, "ten");
            insert.setDate(3, Date.valueOf("2026-12-10"));
            write("prepared insert", insert.executeUpdate());
            insert.setInt(1, 11);
            insert.setNull(2, Types.VARCHAR);
            insert.setNull(3, Types.DATE);
            write("prepared insert of nulls", insert.executeUpdate());
        }
        try (Statement statement = connection.createStatement()) {
            query("after prepared", statement.executeQuery("SELECT * FROM corpus ORDER BY id"));
        }
    }

    private void batches(final Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.addBatch("INSERT INTO corpus VALUES (20, 'batch', NULL)");
            statement.addBatch("UPDATE corpus SET note = 'batched' WHERE id >= 10");
            write("batch", Arrays.toString(statement.executeBatch()));
        }
        try (PreparedStatement insert = connection.prepareStatement("INSERT INTO corpus (id, note) VALUES (?, ?)")) {
            for (int id = 30; id < 33; id++) {
                insert.setInt(1, id);
                insert.setString(2, "row " + id);
                insert.addBatch();
            }
            write("prepared batch", Arrays.toString(insert.executeBatch()));
        }
    }

    private void largeResult(final Connection connection) throws SQLException {
        connection.setAutoCommit(false);
        try (Statement statement = connection.createStatement()) {
            statement.setFetchSize(100);
            long rows = 0;
            long sum = 0;
            int hash = 1;
            try (ResultSet result = statement.executeQuery("SELECT g, md5(g::text) FROM generate_series(1, 5000) g")) {
                while (result.next()) {
                    rows++;
                    sum += result.getLong(1);
                    hash = 31 * hash + result.getString(2).hashCode();
                }
            }
            write("large result", rows + " rows, sum " + sum + ", hash " + hash);
        } finally {
            connection.commit();
            connection.setAutoCommit(true);
        }
    }

    private void transactions(final Connection connection) throws SQLException {
        connection.setAutoCommit(false);
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO corpus VALUES (40, 'rolled back', NULL)");
            connection.rollback();
            statement.executeUpdate("INSERT INTO corpus VALUES (41, 'committed', NULL)");
            connection.commit();
        } finally {
            connection.setAutoCommit(true);
        }
        try (Statement statement = connection.createStatement()) {
            query("transactions", statement.executeQuery("SELECT id, note FROM corpus WHERE id >= 40 ORDER BY id"));
        }
    }

    private void metadata(final Connection connection) throws SQLException {
        final DatabaseMetaData metadata = connection.getMetaData();
        write("product", metadata.getDatabaseProductName() + " " + metadata.getDatabaseMajorVersion());
        query("tables", metadata.getTables(null, JdbcDriverDatabase.SCHEMA, "%", new String[] { "TABLE" }),
                "TABLE_SCHEM", "TABLE_NAME", "TABLE_TYPE");
        query("columns", metadata.getColumns(null, JdbcDriverDatabase.SCHEMA, "account_state", "%"), "COLUMN_NAME",
                "DATA_TYPE", "TYPE_NAME", "COLUMN_SIZE", "DECIMAL_DIGITS", "NULLABLE", "ORDINAL_POSITION");
        query("primary keys", metadata.getPrimaryKeys(null, JdbcDriverDatabase.SCHEMA, "account_state"),
                "TABLE_NAME", "COLUMN_NAME", "KEY_SEQ");
    }

    private void errors(final Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            fails("division by zero", () -> statement.executeQuery("SELECT 1 / 0"));
            fails("unknown table", () -> statement.executeQuery("SELECT * FROM no_such_table"));
            fails("duplicate key", () -> statement.executeUpdate("INSERT INTO corpus VALUES (1, 'again', NULL)"));
            query("after errors", statement.executeQuery("SELECT count(*) FROM corpus"));
        }
        connection.setAutoCommit(false);
        try (Statement statement = connection.createStatement()) {
            fails("error in a transaction", () -> statement.executeQuery("SELECT 1 / 0"));
            fails("statement after it", () -> statement.executeQuery("SELECT 1"));
            connection.rollback();
            query("after the rollback", statement.executeQuery("SELECT 1"));
        } finally {
            connection.setAutoCommit(true);
        }
    }

    private void secondStatementWhileAResultIsOpen(final Connection connection) throws SQLException {
        try (Statement first = connection.createStatement(); Statement second = connection.createStatement()) {
            first.setFetchSize(2);
            final ResultSet open = first.executeQuery("SELECT g FROM generate_series(1, 10) g");
            open.next();
            write("second statement", second.executeUpdate("INSERT INTO corpus VALUES (50, 'while open', NULL)"));
            final List<Integer> rest = new ArrayList<>();
            while (open.next()) {
                rest.add(open.getInt(1));
            }
            write("rest of the open result", rest.toString());
        }
    }

    private void query(final String step, final ResultSet result, final String... only) throws SQLException {
        try (result) {
            final ResultSetMetaData columns = result.getMetaData();
            final List<String> names = new ArrayList<>();
            if (only.length == 0) {
                for (int index = 1; index <= columns.getColumnCount(); index++) {
                    names.add(columns.getColumnLabel(index));
                    final boolean vendors = columns.getColumnType(index) == Types.OTHER;
                    write(step, "column " + columns.getColumnLabel(index) + " " + columns.getColumnType(index) + " "
                            + columns.getColumnTypeName(index) + " " + (vendors ? "" : columns.getColumnClassName(index)));
                }
            } else {
                names.addAll(List.of(only));
            }
            while (result.next()) {
                final List<String> values = new ArrayList<>();
                for (final String name : names) {
                    values.add(value(result, name));
                }
                write(step, "row " + values);
            }
        }
    }

    private static String value(final ResultSet result, final String column) throws SQLException {
        final Object object = result.getObject(column);
        if (object == null) {
            return "null";
        }
        if (result.getMetaData().getColumnType(result.findColumn(column)) == Types.OTHER) {
            return result.getString(column);
        }
        final String shown = object instanceof byte[] bytes ? HexFormat.of().formatHex(bytes) : object.toString();
        final String kind = object instanceof java.sql.Array ? "Array" : object.getClass().getSimpleName();
        return result.getString(column) + " / " + kind + " " + shown;
    }

    private void fails(final String step, final Failing call) {
        try {
            call.run();
            write(step, "no error");
        } catch (final SQLException exception) {
            write(step, exception.getSQLState() + " " + exception.getMessage());
        }
    }

    private void write(final String step, final Object answer) {
        this.transcript.add(step + ": " + answer);
    }

    @FunctionalInterface
    private interface Failing {
        void run() throws SQLException;
    }
}

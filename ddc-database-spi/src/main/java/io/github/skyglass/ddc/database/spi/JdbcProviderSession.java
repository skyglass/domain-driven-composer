package io.github.skyglass.ddc.database.spi;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.JDBCType;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A provider session on a database's own JDBC driver: statements, results, metadata, and errors as the driver gives
 * them, mapped onto the provider-neutral types of the SPI and nothing else (ADR-151). A provider that has a JDBC driver
 * opens its connection and wraps it here.
 */
public final class JdbcProviderSession implements ProviderSession {
    private static final int FETCH_SIZE = 1_000;
    private final Connection connection;
    private final Runnable afterClose;
    private final AtomicReference<Statement> running = new AtomicReference<>();

    /** @param connection the session's connection, opened with the client's own login */
    public JdbcProviderSession(final Connection connection) {
        this(connection, () -> {
            // nothing else to release
        });
    }

    /**
     * @param connection the session's connection, opened with the client's own login
     * @param afterClose what the provider releases once the session closed
     */
    public JdbcProviderSession(final Connection connection, final Runnable afterClose) {
        this.connection = connection;
        this.afterClose = afterClose;
    }

    @Override
    public StatementResult execute(final String sql) throws ProviderException {
        final Statement statement = attempt(this.connection::createStatement);
        try {
            statement.setFetchSize(FETCH_SIZE);
            this.running.set(statement);
            final boolean rows = statement.execute(sql);
            return result(statement, rows);
        } catch (final SQLException exception) {
            closeQuietly(statement);
            throw refused(exception);
        } finally {
            this.running.compareAndSet(statement, null);
        }
    }

    @Override
    public long[] executeBatch(final List<String> statements) throws ProviderException {
        try (Statement statement = this.connection.createStatement()) {
            this.running.set(statement);
            for (final String sql : statements) {
                statement.addBatch(sql);
            }
            return statement.executeLargeBatch();
        } catch (final SQLException exception) {
            throw refused(exception);
        } finally {
            this.running.set(null);
        }
    }

    @Override
    public PreparedStatement prepare(final String sql) throws ProviderException {
        final java.sql.PreparedStatement prepared = attempt(() -> this.connection.prepareStatement(sql));
        return new Prepared(prepared);
    }

    @Override
    public ResultRows metadata(final MetadataQuery query) throws ProviderException {
        try {
            final DatabaseMetaData metadata = this.connection.getMetaData();
            final ResultSet rows = switch (query) {
                case MetadataQuery.Schemas(final String catalog, final String schemas) ->
                    metadata.getSchemas(catalog, schemas);
                case MetadataQuery.Tables(final String catalog, final String schemas, final String tables,
                        final List<String> types) ->
                    metadata.getTables(catalog, schemas, tables, types.isEmpty() ? null : types.toArray(String[]::new));
                case MetadataQuery.Columns(final String catalog, final String schemas, final String tables,
                        final String columns) ->
                    metadata.getColumns(catalog, schemas, tables, columns);
                case MetadataQuery.PrimaryKeys(final String catalog, final String schema, final String table) ->
                    metadata.getPrimaryKeys(catalog, schema, table);
                case MetadataQuery.Types() -> metadata.getTypeInfo();
            };
            return new Rows(rows.getStatement(), rows);
        } catch (final SQLException exception) {
            throw refused(exception);
        }
    }

    @Override
    public void setAutocommit(final boolean autocommit) throws ProviderException {
        try {
            this.connection.setAutoCommit(autocommit);
        } catch (final SQLException exception) {
            throw refused(exception);
        }
    }

    @Override
    public void commit() throws ProviderException {
        try {
            this.connection.commit();
        } catch (final SQLException exception) {
            throw refused(exception);
        }
    }

    @Override
    public void rollback() throws ProviderException {
        try {
            this.connection.rollback();
        } catch (final SQLException exception) {
            throw refused(exception);
        }
    }

    @Override
    public void cancel() {
        final Statement statement = this.running.get();
        if (statement != null) {
            try {
                statement.cancel();
            } catch (final SQLException _) {
                // the statement ended already
            }
        }
    }

    @Override
    public void close() {
        try {
            this.connection.close();
        } catch (final SQLException _) {
            // the database closed it already
        } finally {
            this.afterClose.run();
        }
    }

    /**
     * @param exception what the driver threw
     * @return the database's refusal, its SQLSTATE and message unchanged
     */
    public static ProviderException refused(final SQLException exception) {
        return new ProviderException(exception.getSQLState(), exception.getMessage(), exception);
    }

    private StatementResult result(final Statement statement, final boolean rows) throws SQLException {
        if (rows) {
            return new StatementResult.Rows(new Rows(statement, statement.getResultSet()));
        }
        final long count = Math.max(statement.getLargeUpdateCount(), 0);
        statement.close();
        return new StatementResult.UpdateCount(count);
    }

    private static <T> T attempt(final SqlCall<T> call) throws ProviderException {
        try {
            return call.call();
        } catch (final SQLException exception) {
            throw refused(exception);
        }
    }

    private static void closeQuietly(final Statement statement) {
        try {
            statement.close();
        } catch (final SQLException _) {
            // closed already
        }
    }

    @FunctionalInterface
    private interface SqlCall<T> {
        T call() throws SQLException;
    }

    private final class Prepared implements PreparedStatement {
        private final java.sql.PreparedStatement statement;

        Prepared(final java.sql.PreparedStatement statement) {
            this.statement = statement;
        }

        @Override
        public StatementResult execute(final List<Object> parameters) throws ProviderException {
            try {
                bind(parameters);
                JdbcProviderSession.this.running.set(this.statement);
                return result(this.statement.execute());
            } catch (final SQLException exception) {
                throw refused(exception);
            } finally {
                JdbcProviderSession.this.running.compareAndSet(this.statement, null);
            }
        }

        @Override
        public long[] executeBatch(final List<List<Object>> parameterSets) throws ProviderException {
            try {
                for (final List<Object> parameters : parameterSets) {
                    bind(parameters);
                    this.statement.addBatch();
                }
                JdbcProviderSession.this.running.set(this.statement);
                return this.statement.executeLargeBatch();
            } catch (final SQLException exception) {
                throw refused(exception);
            } finally {
                JdbcProviderSession.this.running.compareAndSet(this.statement, null);
            }
        }

        @Override
        public void close() throws ProviderException {
            try {
                this.statement.close();
            } catch (final SQLException exception) {
                throw refused(exception);
            }
        }

        /** @return its rows, which keep the statement open for reuse, or its update count */
        private StatementResult result(final boolean rows) throws SQLException {
            if (rows) {
                return new StatementResult.Rows(new Rows(null, this.statement.getResultSet()));
            }
            return new StatementResult.UpdateCount(Math.max(this.statement.getLargeUpdateCount(), 0));
        }

        private void bind(final List<Object> parameters) throws SQLException {
            for (int index = 0; index < parameters.size(); index++) {
                this.statement.setObject(index + 1, parameters.get(index));
            }
        }
    }

    /** Rows of a JDBC result; closing them closes their statement, unless it is a prepared statement kept for reuse. */
    private static final class Rows implements ResultRows {
        private final Statement owner;
        private final ResultSet results;
        private final List<ResultColumn> columns;
        private boolean exhausted;

        Rows(final Statement owner, final ResultSet results) throws SQLException {
            this.owner = owner;
            this.results = results;
            this.columns = columns(results.getMetaData());
        }

        @Override
        public List<ResultColumn> columns() {
            return this.columns;
        }

        @Override
        public List<List<Object>> fetch(final int maximum) throws ProviderException {
            final List<List<Object>> chunk = new ArrayList<>();
            try {
                while (!this.exhausted && chunk.size() < maximum) {
                    if (!this.results.next()) {
                        this.exhausted = true;
                        break;
                    }
                    final List<Object> row = new ArrayList<>(this.columns.size());
                    for (int column = 1; column <= this.columns.size(); column++) {
                        row.add(this.results.getObject(column));
                    }
                    chunk.add(row);
                }
                return chunk;
            } catch (final SQLException exception) {
                throw refused(exception);
            }
        }

        @Override
        public void close() throws ProviderException {
            try {
                this.results.close();
                if (this.owner != null) {
                    this.owner.close();
                }
            } catch (final SQLException exception) {
                throw refused(exception);
            }
        }

        private static List<ResultColumn> columns(final ResultSetMetaData metadata) throws SQLException {
            final List<ResultColumn> columns = new ArrayList<>();
            for (int column = 1; column <= metadata.getColumnCount(); column++) {
                columns.add(new ResultColumn(metadata.getColumnLabel(column), type(metadata.getColumnType(column)),
                        metadata.getColumnTypeName(column), metadata.getPrecision(column), metadata.getScale(column),
                        metadata.isNullable(column) != ResultSetMetaData.columnNoNulls));
            }
            return List.copyOf(columns);
        }

        private static JDBCType type(final int code) {
            try {
                return JDBCType.valueOf(code);
            } catch (final IllegalArgumentException _) {
                return JDBCType.OTHER;
            }
        }
    }
}

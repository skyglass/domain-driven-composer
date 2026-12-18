package net.skycomposer.sgc.jdbc;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import net.skycomposer.sgc.errors.ErrorMessage;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * A statement over the gateway's protocol: {@code execute} and {@code executeBatch}, with the database's answers. A
 * new run closes the statement's previous result, as the database's own driver does; a result of another statement
 * stays readable, also in autocommit (ADR-187).
 */
class SgcStatement implements UnsupportedStatementMethods {
    /** The rows of a result's first answer and of each fetch, when neither the URL nor the statement says. */
    static final int DEFAULT_FETCH_SIZE = 1000;
    protected final SgcConnection connection;
    protected final GatewaySession session;
    private final List<String> batch = new ArrayList<>();
    private SgcResultSet resultSet;
    private long updateCount = -1;
    private int fetchSize;
    private long maxRows;
    private int queryTimeout;
    private boolean closed;
    private boolean closeOnCompletion;
    private boolean poolable;
    private SQLWarning warnings;

    SgcStatement(final SgcConnection connection) {
        this.connection = connection;
        this.session = connection.session();
        this.fetchSize = connection.settings().defaultRowFetchSize();
    }

    protected void open() throws SQLException {
        if (this.closed || this.connection.isClosed()) {
            throw new SQLException(ErrorMessage.error("E-JDBC-17").message("The statement is closed.")
                    .mitigation("Create a new statement.").toString(), "55000");
        }
    }

    /** @return the rows a fetch reads */
    protected int rowsPerFetch() {
        return this.fetchSize > 0 ? this.fetchSize : DEFAULT_FETCH_SIZE;
    }

    /**
     * Runs a command that answers a result set or a row count, and keeps it.
     *
     * @param command the command
     * @return whether the result is a result set
     * @throws SQLException the database's error
     */
    protected boolean run(final ObjectNode command) throws SQLException {
        open();
        clearResult();
        this.warnings = null;
        return keep(timed(command.put("fetchSize", rowsPerFetch())));
    }

    /**
     * Runs a command; with a query timeout, the statement is cancelled when it runs longer, as the database's own
     * driver does.
     *
     * @param command the command
     * @return its answer's data
     * @throws SQLException the database's error, such as SQLSTATE {@code 57014} after the timeout
     */
    protected JsonNode timed(final ObjectNode command) throws SQLException {
        final JsonNode answer = this.session.answer(command, generation(), this.queryTimeout == 0 ? null
                : Duration.ofSeconds(this.queryTimeout), this.connection::cancel);
        this.warnings = GatewaySession.chained(this.warnings, this.session.takeWarnings());
        return answer;
    }

    /** @return the connection the statement's commands are bound to, or {@link GatewaySession#ANY_GENERATION} */
    protected int generation() {
        return GatewaySession.ANY_GENERATION;
    }

    private boolean keep(final JsonNode result) {
        if ("resultSet".equals(result.path("resultType").asString(""))) {
            this.resultSet = new SgcResultSet(this, this.session, result.path("resultSet"), rowsPerFetch(),
                    this.maxRows);
            return true;
        }
        this.updateCount = result.path("rowCount").asLong(-1);
        return false;
    }

    protected void clearResult() throws SQLException {
        if (this.resultSet != null) {
            this.resultSet.close();
            this.resultSet = null;
        }
        this.updateCount = -1;
    }

    @Override
    public boolean execute(final String sql) throws SQLException {
        return run(Json.command("execute").put("sqlText", sql));
    }

    @Override
    public ResultSet executeQuery(final String sql) throws SQLException {
        if (!execute(sql)) {
            throw noResultSet();
        }
        return this.resultSet;
    }

    protected static SQLException noResultSet() {
        return new SQLException(ErrorMessage.error("E-JDBC-18").message("No results were returned by the query.")
                .mitigation("Use executeUpdate or execute for a statement without rows.").toString(), "02000");
    }

    protected static SQLException unexpectedResultSet() {
        return new SQLException(ErrorMessage.error("E-JDBC-19").message("A result was returned when none was expected.")
                .mitigation("Use executeQuery or execute for a statement with rows.").toString(), "0100E");
    }

    @Override
    public int executeUpdate(final String sql) throws SQLException {
        return (int) executeLargeUpdate(sql);
    }

    @Override
    public long executeLargeUpdate(final String sql) throws SQLException {
        if (execute(sql)) {
            throw unexpectedResultSet();
        }
        return Math.max(0, this.updateCount);
    }

    @Override
    public ResultSet getResultSet() {
        return this.resultSet;
    }

    @Override
    public int getUpdateCount() {
        return (int) this.updateCount;
    }

    @Override
    public long getLargeUpdateCount() {
        return this.updateCount;
    }

    @Override
    public boolean getMoreResults() throws SQLException {
        clearResult();
        return false;
    }

    @Override
    public boolean getMoreResults(final int current) throws SQLException {
        return getMoreResults();
    }

    @Override
    public void addBatch(final String sql) throws SQLException {
        open();
        this.batch.add(sql);
    }

    @Override
    public void clearBatch() {
        this.batch.clear();
    }

    @Override
    public int[] executeBatch() throws SQLException {
        final long[] counts = executeLargeBatch();
        final int[] narrow = new int[counts.length];
        for (int index = 0; index < counts.length; index++) {
            narrow[index] = (int) counts[index];
        }
        return narrow;
    }

    @Override
    public long[] executeLargeBatch() throws SQLException {
        open();
        clearResult();
        if (this.batch.isEmpty()) {
            return new long[0];
        }
        final ObjectNode command = Json.command("executeBatch");
        this.batch.forEach(command.putArray("sqlTexts")::add);
        this.batch.clear();
        return counts(timed(command));
    }

    protected static long[] counts(final JsonNode answer) {
        final JsonNode values = answer.path("rowCounts");
        final long[] counts = new long[values.size()];
        for (int index = 0; index < counts.length; index++) {
            counts[index] = values.path(index).asLong(SUCCESS_NO_INFO);
        }
        return counts;
    }

    @Override
    public void cancel() throws SQLException {
        open();
        this.connection.cancel();
    }

    @Override
    public Connection getConnection() {
        return this.connection;
    }

    @Override
    public void close() throws SQLException {
        if (!this.closed) {
            clearResult();
            this.closed = true;
        }
    }

    @Override
    public boolean isClosed() {
        return this.closed;
    }

    @Override
    public int getFetchSize() {
        return this.fetchSize;
    }

    @Override
    public void setFetchSize(final int rows) throws SQLException {
        if (rows < 0) {
            throw new SQLException(ErrorMessage.error("E-JDBC-20").message("The fetch size {{rows}} is negative.", rows)
                    .mitigation("Pass 0 for the default or a positive number of rows.").toString(), "22023");
        }
        this.fetchSize = rows;
    }

    @Override
    public int getMaxRows() {
        return (int) this.maxRows;
    }

    @Override
    public void setMaxRows(final int rows) {
        this.maxRows = Math.max(0, rows);
    }

    @Override
    public long getLargeMaxRows() {
        return this.maxRows;
    }

    @Override
    public void setLargeMaxRows(final long rows) {
        this.maxRows = Math.max(0, rows);
    }

    @Override
    public int getQueryTimeout() {
        return this.queryTimeout;
    }

    @Override
    public void setQueryTimeout(final int seconds) {
        this.queryTimeout = Math.max(0, seconds);
    }

    @Override
    public int getMaxFieldSize() {
        return 0;
    }

    @Override
    public void setMaxFieldSize(final int max) {
        // The driver keeps no limit per field.
    }

    @Override
    public void setEscapeProcessing(final boolean enable) {
        // The gateway passes SQL through unchanged.
    }

    @Override
    public int getResultSetConcurrency() {
        return ResultSet.CONCUR_READ_ONLY;
    }

    @Override
    public int getResultSetType() {
        return ResultSet.TYPE_FORWARD_ONLY;
    }

    @Override
    public int getResultSetHoldability() {
        return ResultSet.HOLD_CURSORS_OVER_COMMIT;
    }

    @Override
    public int getFetchDirection() {
        return ResultSet.FETCH_FORWARD;
    }

    @Override
    public void setFetchDirection(final int direction) throws SQLException {
        if (direction != ResultSet.FETCH_FORWARD) {
            throw Unsupported.feature("Statement.setFetchDirection");
        }
    }

    @Override
    public SQLWarning getWarnings() {
        return this.warnings;
    }

    @Override
    public void clearWarnings() {
        this.warnings = null;
    }

    @Override
    public void closeOnCompletion() {
        this.closeOnCompletion = true;
    }

    @Override
    public boolean isCloseOnCompletion() {
        return this.closeOnCompletion;
    }

    @Override
    public void setPoolable(final boolean poolable) {
        this.poolable = poolable;
    }

    @Override
    public boolean isPoolable() {
        return this.poolable;
    }

    @Override
    public <T> T unwrap(final Class<T> type) throws SQLException {
        if (type.isInstance(this)) {
            return type.cast(this);
        }
        throw Unsupported.feature("Statement.unwrap(" + type.getName() + ")");
    }

    @Override
    public boolean isWrapperFor(final Class<?> type) {
        return type.isInstance(this);
    }
}

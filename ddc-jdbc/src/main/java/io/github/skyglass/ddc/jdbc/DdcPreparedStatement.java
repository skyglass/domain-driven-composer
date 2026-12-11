package io.github.skyglass.ddc.jdbc;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Date;
import java.sql.ParameterMetaData;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Calendar;
import java.util.List;
import java.util.UUID;

import io.github.skyglass.ddc.errors.ErrorMessage;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * A prepared statement over the gateway's protocol: {@code createPreparedStatement} once, then
 * {@code executePreparedStatement} with one list of parameters, or several for a batch, and
 * {@code closePreparedStatement}. It keeps its parameters after a run, as the database's own driver does. A value
 * that JSON cannot carry with its type (a date, a time, bytes, a UUID) goes as {@code {"type": ..., "value": ...}}.
 */
final class DdcPreparedStatement extends DdcStatement implements UnsupportedPreparedStatementMethods {
    private static final String STATEMENT_HANDLE = "statementHandle";
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    private final String sql;
    private int handle;
    private int generation;
    private final int count;
    private final List<JsonNode[]> batch = new ArrayList<>();
    private JsonNode[] parameters;

    DdcPreparedStatement(final DdcConnection connection, final String sql) throws SQLException {
        super(connection);
        this.sql = sql;
        prepare();
        this.count = Placeholders.count(sql);
        this.parameters = new JsonNode[this.count];
    }

    private void prepare() throws SQLException {
        this.session.connect();
        this.generation = this.session.generation();
        this.handle = this.session.answer(Json.command("createPreparedStatement").put("sqlText", this.sql),
                this.generation, null, null).path(STATEMENT_HANDLE).asInt();
    }

    /** Prepares the statement again on a new connection, after the driver connected again (ADR-195). */
    private void prepareOnTheCurrentConnection() throws SQLException {
        this.session.connect();
        if (this.session.generation() != this.generation) {
            prepare();
        }
    }

    @Override
    protected int generation() {
        return this.generation;
    }

    private ObjectNode command(final List<JsonNode[]> runs) throws SQLException {
        prepareOnTheCurrentConnection();
        final ObjectNode command = Json.command("executePreparedStatement").put(STATEMENT_HANDLE, this.handle);
        final ArrayNode sets = command.putArray("parameters");
        for (final JsonNode[] run : runs) {
            final ArrayNode values = sets.addArray();
            for (final JsonNode value : run) {
                values.add(value);
            }
        }
        return command;
    }

    private JsonNode[] complete() throws SQLException {
        for (int index = 0; index < this.parameters.length; index++) {
            if (this.parameters[index] == null) {
                throw new SQLException(ErrorMessage.error("E-JDBC-21")
                        .message("No value specified for parameter {{index}}.", index + 1)
                        .mitigation("Set every parameter before running the statement.").toString(), "22023");
            }
        }
        return this.parameters.clone();
    }

    @Override
    public boolean execute() throws SQLException {
        return run(command(List.<JsonNode[]>of(complete())));
    }

    @Override
    public ResultSet executeQuery() throws SQLException {
        if (!execute()) {
            throw noResultSet();
        }
        return getResultSet();
    }

    @Override
    public int executeUpdate() throws SQLException {
        return (int) executeLargeUpdate();
    }

    @Override
    public long executeLargeUpdate() throws SQLException {
        if (execute()) {
            throw unexpectedResultSet();
        }
        return Math.max(0, getLargeUpdateCount());
    }

    @Override
    public void addBatch() throws SQLException {
        open();
        this.batch.add(complete());
    }

    @Override
    public void clearBatch() {
        this.batch.clear();
    }

    @Override
    public long[] executeLargeBatch() throws SQLException {
        open();
        clearResult();
        if (this.batch.isEmpty()) {
            return new long[0];
        }
        try {
            return counts(timed(command(this.batch)));
        } finally {
            this.batch.clear();
        }
    }

    @Override
    public boolean execute(final String other) throws SQLException {
        throw onPrepared("execute(String)");
    }

    @Override
    public ResultSet executeQuery(final String other) throws SQLException {
        throw onPrepared("executeQuery(String)");
    }

    @Override
    public int executeUpdate(final String other) throws SQLException {
        throw onPrepared("executeUpdate(String)");
    }

    @Override
    public long executeLargeUpdate(final String other) throws SQLException {
        throw onPrepared("executeLargeUpdate(String)");
    }

    @Override
    public void addBatch(final String other) throws SQLException {
        throw onPrepared("addBatch(String)");
    }

    private static SQLException onPrepared(final String method) {
        return new SQLException(ErrorMessage.error("E-JDBC-22")
                .message("Can't use query methods that take a query string on a PreparedStatement: {{method|uq}}.",
                        method)
                .mitigation("Use a Statement for other SQL.").toString(), "42809");
    }

    @Override
    public ResultSetMetaData getMetaData() throws SQLException {
        final ResultSet result = getResultSet();
        return result == null ? null : result.getMetaData();
    }

    @Override
    public ParameterMetaData getParameterMetaData() {
        return new DdcParameterMetaData(this.count);
    }

    @Override
    public void close() throws SQLException {
        if (!isClosed()) {
            super.close();
            if (this.session.isOpen() && this.session.generation() == this.generation) {
                this.session.answer(Json.command("closePreparedStatement").put(STATEMENT_HANDLE, this.handle));
            }
        }
    }

    @Override
    public String toString() {
        return this.sql;
    }

    private void set(final int index, final JsonNode value) throws SQLException {
        open();
        if (index < 1 || index > this.parameters.length) {
            throw new SQLException(ErrorMessage.error("E-JDBC-23")
                    .message("The column index is out of range: {{index}}, number of columns: {{count}}.", index,
                            this.parameters.length)
                    .mitigation("Pass an index from 1 to the number of ? in the statement.").toString(), "22023");
        }
        this.parameters[index - 1] = value;
    }

    private static JsonNode typed(final String type, final String value) {
        return NODES.objectNode().put("type", type).put("value", value);
    }

    @Override
    public void clearParameters() {
        this.parameters = new JsonNode[this.count];
    }

    @Override
    public void setNull(final int index, final int sqlType) throws SQLException {
        set(index, NODES.nullNode());
    }

    @Override
    public void setNull(final int index, final int sqlType, final String typeName) throws SQLException {
        setNull(index, sqlType);
    }

    @Override
    public void setBoolean(final int index, final boolean value) throws SQLException {
        set(index, NODES.booleanNode(value));
    }

    @Override
    public void setByte(final int index, final byte value) throws SQLException {
        set(index, NODES.numberNode(value));
    }

    @Override
    public void setShort(final int index, final short value) throws SQLException {
        set(index, NODES.numberNode(value));
    }

    @Override
    public void setInt(final int index, final int value) throws SQLException {
        set(index, NODES.numberNode(value));
    }

    @Override
    public void setLong(final int index, final long value) throws SQLException {
        set(index, NODES.numberNode(value));
    }

    @Override
    public void setFloat(final int index, final float value) throws SQLException {
        set(index, Float.isFinite(value) ? NODES.numberNode(value) : typed("REAL", String.valueOf(value)));
    }

    @Override
    public void setDouble(final int index, final double value) throws SQLException {
        set(index, Double.isFinite(value) ? NODES.numberNode(value) : typed("DOUBLE", String.valueOf(value)));
    }

    @Override
    public void setBigDecimal(final int index, final BigDecimal value) throws SQLException {
        set(index, value == null ? NODES.nullNode() : NODES.numberNode(value));
    }

    @Override
    public void setString(final int index, final String value) throws SQLException {
        set(index, value == null ? NODES.nullNode() : NODES.stringNode(value));
    }

    @Override
    public void setNString(final int index, final String value) throws SQLException {
        setString(index, value);
    }

    @Override
    public void setBytes(final int index, final byte[] value) throws SQLException {
        set(index, value == null ? NODES.nullNode() : typed("BINARY", Base64.getEncoder().encodeToString(value)));
    }

    @Override
    public void setDate(final int index, final Date value) throws SQLException {
        set(index, value == null ? NODES.nullNode() : typed("DATE", value.toLocalDate().toString()));
    }

    @Override
    public void setDate(final int index, final Date value, final Calendar calendar) throws SQLException {
        setDate(index, value);
    }

    @Override
    public void setTime(final int index, final Time value) throws SQLException {
        set(index, value == null ? NODES.nullNode() : typed("TIME", value.toLocalTime().toString()));
    }

    @Override
    public void setTime(final int index, final Time value, final Calendar calendar) throws SQLException {
        setTime(index, value);
    }

    @Override
    public void setTimestamp(final int index, final Timestamp value) throws SQLException {
        set(index, value == null ? NODES.nullNode() : typed("TIMESTAMP", value.toLocalDateTime().toString()));
    }

    @Override
    public void setTimestamp(final int index, final Timestamp value, final Calendar calendar) throws SQLException {
        setTimestamp(index, value);
    }

    @Override
    public void setBinaryStream(final int index, final InputStream value) throws SQLException {
        setBytes(index, value == null ? null : read(value));
    }

    @Override
    public void setBinaryStream(final int index, final InputStream value, final int length) throws SQLException {
        setBinaryStream(index, value);
    }

    @Override
    public void setBinaryStream(final int index, final InputStream value, final long length) throws SQLException {
        setBinaryStream(index, value);
    }

    @Override
    public void setCharacterStream(final int index, final Reader value) throws SQLException {
        setString(index, value == null ? null : read(value));
    }

    @Override
    public void setCharacterStream(final int index, final Reader value, final int length) throws SQLException {
        setCharacterStream(index, value);
    }

    @Override
    public void setCharacterStream(final int index, final Reader value, final long length) throws SQLException {
        setCharacterStream(index, value);
    }

    private static byte[] read(final InputStream input) throws SQLException {
        try {
            final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            input.transferTo(bytes);
            return bytes.toByteArray();
        } catch (final IOException exception) {
            throw unreadable(exception);
        }
    }

    private static String read(final Reader input) throws SQLException {
        try {
            final StringBuilder text = new StringBuilder();
            final char[] buffer = new char[8192];
            for (int read = input.read(buffer); read >= 0; read = input.read(buffer)) {
                text.append(buffer, 0, read);
            }
            return text.toString();
        } catch (final IOException exception) {
            throw unreadable(exception);
        }
    }

    private static SQLException unreadable(final IOException cause) {
        return new SQLException(ErrorMessage.error("E-JDBC-24")
                .message("The stream of a parameter cannot be read: {{cause|uq}}.", String.valueOf(cause.getMessage()))
                .mitigation("Pass a stream that can be read to its end.").toString(), "22023", cause);
    }

    @Override
    public void setObject(final int index, final Object value) throws SQLException {
        if (value == null) {
            setNull(index, Types.NULL);
        } else if (value instanceof String text) {
            setString(index, text);
        } else if (value instanceof Number number) {
            setNumber(index, number);
        } else if (value instanceof Boolean flag) {
            setBoolean(index, flag);
        } else if (value instanceof byte[] bytes) {
            setBytes(index, bytes);
        } else {
            setTimeOrOther(index, value);
        }
    }

    private void setNumber(final int index, final Number number) throws SQLException {
        if (number instanceof BigDecimal decimal) {
            setBigDecimal(index, decimal);
        } else if (number instanceof BigInteger whole) {
            setBigDecimal(index, new BigDecimal(whole));
        } else if (number instanceof Double || number instanceof Float) {
            setDouble(index, number.doubleValue());
        } else {
            setLong(index, number.longValue());
        }
    }

    private void setTimeOrOther(final int index, final Object value) throws SQLException {
        if (value instanceof Timestamp timestamp) {
            setTimestamp(index, timestamp);
        } else if (value instanceof Date date) {
            setDate(index, date);
        } else if (value instanceof Time time) {
            setTime(index, time);
        } else if (value instanceof LocalDate date) {
            set(index, typed("DATE", date.toString()));
        } else if (value instanceof LocalTime time) {
            set(index, typed("TIME", time.toString()));
        } else if (value instanceof LocalDateTime timestamp) {
            set(index, typed("TIMESTAMP", timestamp.toString()));
        } else if (value instanceof OffsetDateTime timestamp) {
            set(index, typed("TIMESTAMP_WITH_TIMEZONE", timestamp.toString()));
        } else if (value instanceof Instant instant) {
            set(index, typed("TIMESTAMP_WITH_TIMEZONE", instant.atOffset(ZoneOffset.UTC).toString()));
        } else if (value instanceof UUID uuid) {
            set(index, typed("UUID", uuid.toString()));
        } else {
            throw Unsupported.feature("PreparedStatement.setObject(" + value.getClass().getName() + ")");
        }
    }

    @Override
    public void setObject(final int index, final Object value, final int targetSqlType) throws SQLException {
        setObject(index, value);
    }

    @Override
    public void setObject(final int index, final Object value, final int targetSqlType, final int scale)
            throws SQLException {
        setObject(index, value);
    }
}

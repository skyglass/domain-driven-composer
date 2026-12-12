package io.github.skyglass.ddc.jdbc;

import static io.github.skyglass.ddc.jdbc.DdcConnectionTest.login;
import static io.github.skyglass.ddc.jdbc.DdcConnectionTest.settings;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Date;
import java.sql.ParameterMetaData;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Time;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Calendar;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class DdcPreparedStatementTest {
    private static final String PREPARED = "{\"statementHandle\":3}";
    private static final String UPDATED = "{\"resultType\":\"rowCount\",\"rowCount\":1}";

    private ScriptedTransport gateway;
    private DdcConnection connection;

    @BeforeEach
    void connect() throws SQLException {
        this.gateway = new ScriptedTransport().loggedIn();
        this.connection = DdcConnection.open(settings("jdbc:ddc://gw/bank", login("teller", "secret")), this.gateway);
    }

    private JsonNode values() {
        return this.gateway.last().path("parameters").get(0);
    }

    @Test
    void preparesOnceAndRunsWithItsParameters() throws SQLException {
        this.gateway.ok(PREPARED).ok(UPDATED).ok(UPDATED).ok(null);
        final PreparedStatement statement = this.connection.prepareStatement(
                "UPDATE account_state SET balance = ? WHERE account_id = ?");
        assertThat(this.gateway.last().path("command").asString()).isEqualTo("createPreparedStatement");
        assertThat(this.gateway.last().path("sqlText").asString()).startsWith("UPDATE account_state");
        statement.setBigDecimal(1, new BigDecimal("250.00"));
        statement.setString(2, "A-1");
        assertThat(statement.executeUpdate()).isEqualTo(1);
        assertThat(this.gateway.last().path("command").asString()).isEqualTo("executePreparedStatement");
        assertThat(this.gateway.last().path("statementHandle").asInt()).isEqualTo(3);
        assertThat(values().get(0).decimalValue()).isEqualByComparingTo("250.00");
        assertThat(values().get(1).asString()).isEqualTo("A-1");
        assertThat(statement.executeLargeUpdate()).isEqualTo(1);
        assertThat(statement).hasToString("UPDATE account_state SET balance = ? WHERE account_id = ?");
        statement.close();
        statement.close();
        assertThat(this.gateway.last().path("command").asString()).isEqualTo("closePreparedStatement");
        assertThat(this.gateway.last().path("statementHandle").asInt()).isEqualTo(3);
    }

    @Test
    void readsTheRowsOfAQuery() throws SQLException {
        this.gateway.ok(PREPARED).ok(DdcStatementTest.BALANCES).ok(DdcStatementTest.REST).ok(null).ok(UPDATED);
        final PreparedStatement statement = this.connection.prepareStatement("SELECT balance FROM t WHERE id = ?");
        statement.setInt(1, 1);
        assertThat(statement.executeQuery().next()).isTrue();
        assertThat(statement.getMetaData().getColumnName(1)).isEqualTo("balance");
        assertThatThrownBy(statement::executeQuery).hasMessageStartingWith("E-JDBC-18");
    }

    @Test
    void sendsEveryTypeAsItsJsonValueOrTypedValue() throws SQLException {
        this.gateway.ok(PREPARED).ok(UPDATED);
        final PreparedStatement statement = this.connection.prepareStatement("INSERT INTO t VALUES ("
                + "?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
        statement.setBoolean(1, true);
        statement.setByte(2, (byte) 1);
        statement.setShort(3, (short) 2);
        statement.setLong(4, 3L);
        statement.setFloat(5, 1.5f);
        statement.setDouble(6, 2.5);
        statement.setFloat(7, Float.NaN);
        statement.setDouble(8, Double.POSITIVE_INFINITY);
        statement.setBytes(9, new byte[] { 1, 2, 3 });
        statement.setDate(10, Date.valueOf("2026-12-08"));
        statement.setTime(11, Time.valueOf("09:59:30"));
        statement.setTimestamp(12, Timestamp.valueOf("2026-12-08 09:59:30"));
        statement.setNull(13, Types.INTEGER);
        statement.setNString(14, "Anna");
        statement.setDate(15, Date.valueOf("2026-12-08"), Calendar.getInstance());
        statement.setTime(16, Time.valueOf("09:59:30"), Calendar.getInstance());
        statement.setTimestamp(17, Timestamp.valueOf("2026-12-08 09:59:30"), Calendar.getInstance());
        statement.setNull(18, Types.OTHER, "uuid");
        statement.setBigDecimal(19, null);
        statement.execute();
        final JsonNode values = values();
        assertThat(values.get(0).asBoolean()).isTrue();
        assertThat(values.get(1).asInt()).isEqualTo(1);
        assertThat(values.get(2).asInt()).isEqualTo(2);
        assertThat(values.get(3).asLong()).isEqualTo(3L);
        assertThat(values.get(4).asDouble()).isEqualTo(1.5);
        assertThat(values.get(5).asDouble()).isEqualTo(2.5);
        assertThat(values.get(6)).hasToString("{\"type\":\"REAL\",\"value\":\"NaN\"}");
        assertThat(values.get(7)).hasToString("{\"type\":\"DOUBLE\",\"value\":\"Infinity\"}");
        assertThat(values.get(8)).hasToString("{\"type\":\"BINARY\",\"value\":\"AQID\"}");
        assertThat(values.get(9)).hasToString("{\"type\":\"DATE\",\"value\":\"2026-12-08\"}");
        assertThat(values.get(10)).hasToString("{\"type\":\"TIME\",\"value\":\"09:59:30\"}");
        assertThat(values.get(11)).hasToString("{\"type\":\"TIMESTAMP\",\"value\":\"2026-12-08T09:59:30\"}");
        assertThat(values.get(12).isNull()).isTrue();
        assertThat(values.get(13).asString()).isEqualTo("Anna");
        assertThat(values.get(14).path("type").asString()).isEqualTo("DATE");
        assertThat(values.get(15).path("type").asString()).isEqualTo("TIME");
        assertThat(values.get(16).path("type").asString()).isEqualTo("TIMESTAMP");
        assertThat(values.get(17).isNull()).isTrue();
        assertThat(values.get(18).isNull()).isTrue();
    }

    @Test
    void mapsObjectsAsPostgresqlsDriverDoes() throws SQLException {
        this.gateway.ok(PREPARED).ok(UPDATED);
        final UUID key = UUID.fromString("6f1c2b0e-0000-4000-8000-000000000001");
        final Object[] objects = { null, "a", 1, new BigDecimal("1.10"), BigInteger.TEN, 2.5d, true, new byte[] { 1 },
            Timestamp.valueOf("2026-12-08 09:59:30"), Date.valueOf("2026-12-08"), Time.valueOf("09:59:30"),
            LocalDate.of(2026, 12, 8), LocalTime.of(9, 59, 30), LocalDateTime.of(2026, 12, 8, 9, 59, 30),
            OffsetDateTime.parse("2026-12-08T09:59:30+01:00"), Instant.parse("2026-12-08T08:59:30Z"), key };
        final PreparedStatement statement = this.connection.prepareStatement("SELECT " + "?, ".repeat(16) + "?");
        for (int index = 0; index < objects.length; index++) {
            statement.setObject(index + 1, objects[index], index % 2 == 0 ? Types.OTHER : Types.VARCHAR);
        }
        statement.execute();
        final JsonNode values = values();
        assertThat(values.get(0).isNull()).isTrue();
        assertThat(values.get(1).asString()).isEqualTo("a");
        assertThat(values.get(2).asLong()).isEqualTo(1L);
        assertThat(values.get(3).decimalValue()).isEqualByComparingTo("1.10");
        assertThat(values.get(4).decimalValue()).isEqualByComparingTo("10");
        assertThat(values.get(5).asDouble()).isEqualTo(2.5);
        assertThat(values.get(6).asBoolean()).isTrue();
        assertThat(values.get(7).path("type").asString()).isEqualTo("BINARY");
        assertThat(values.get(8).path("type").asString()).isEqualTo("TIMESTAMP");
        assertThat(values.get(9).path("type").asString()).isEqualTo("DATE");
        assertThat(values.get(10).path("type").asString()).isEqualTo("TIME");
        assertThat(values.get(11)).hasToString("{\"type\":\"DATE\",\"value\":\"2026-12-08\"}");
        assertThat(values.get(12)).hasToString("{\"type\":\"TIME\",\"value\":\"09:59:30\"}");
        assertThat(values.get(13)).hasToString("{\"type\":\"TIMESTAMP\",\"value\":\"2026-12-08T09:59:30\"}");
        assertThat(values.get(14))
                .hasToString("{\"type\":\"TIMESTAMP_WITH_TIMEZONE\",\"value\":\"2026-12-08T09:59:30+01:00\"}");
        assertThat(values.get(15))
                .hasToString("{\"type\":\"TIMESTAMP_WITH_TIMEZONE\",\"value\":\"2026-12-08T08:59:30Z\"}");
        assertThat(values.get(16)).hasToString("{\"type\":\"UUID\",\"value\":\"" + key + "\"}");
        assertThatThrownBy(() -> statement.setObject(1, new StringBuilder("x"), Types.OTHER, 0))
                .isInstanceOf(SQLFeatureNotSupportedException.class);
    }

    @Test
    void readsStreamsIntoTheirValue() throws SQLException {
        this.gateway.ok(PREPARED).ok(UPDATED);
        final PreparedStatement statement = this.connection.prepareStatement("SELECT ?, ?, ?, ?, ?, ?, ?, ?");
        statement.setBinaryStream(1, new ByteArrayInputStream(new byte[] { 1, 2, 3 }));
        statement.setBinaryStream(2, new ByteArrayInputStream(new byte[] { 4 }), 1);
        statement.setBinaryStream(3, new ByteArrayInputStream(new byte[] { 5 }), 1L);
        statement.setBinaryStream(4, null);
        statement.setCharacterStream(5, new StringReader("text"));
        statement.setCharacterStream(6, new StringReader("a"), 1);
        statement.setCharacterStream(7, new StringReader("b"), 1L);
        statement.setCharacterStream(8, null);
        statement.execute();
        final JsonNode values = values();
        assertThat(values.get(0).path("value").asString()).isEqualTo("AQID");
        assertThat(values.get(3).isNull()).isTrue();
        assertThat(values.get(4).asString()).isEqualTo("text");
        assertThat(values.get(6).asString()).isEqualTo("b");
        assertThat(values.get(7).isNull()).isTrue();
        final InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("disk gone");
            }
        };
        assertThatThrownBy(() -> statement.setBinaryStream(1, broken)).hasMessageStartingWith("E-JDBC-24")
                .hasMessageContaining("disk gone");
    }

    @Test
    void runsABatchOfParameterSets() throws SQLException {
        this.gateway.ok(PREPARED).ok("{\"rowCounts\":[1,1]}");
        final PreparedStatement statement = this.connection.prepareStatement("INSERT INTO t VALUES (?)");
        assertThat(statement.executeBatch()).isEmpty();
        statement.setInt(1, 1);
        statement.addBatch();
        statement.setInt(1, 2);
        statement.addBatch();
        assertThat(statement.executeBatch()).containsExactly(1, 1);
        assertThat(this.gateway.last().path("parameters")).hasSize(2);
        assertThat(this.gateway.last().path("parameters").get(1).get(0).asInt()).isEqualTo(2);
        statement.addBatch();
        statement.clearBatch();
        assertThat(statement.executeLargeBatch()).isEmpty();
    }

    @Test
    void refusesWhatAPreparedStatementCannotDo() throws SQLException {
        this.gateway.ok(PREPARED);
        final PreparedStatement statement = this.connection.prepareStatement("SELECT ?, ?");
        statement.setInt(1, 1);
        assertThatThrownBy(statement::execute).hasMessageStartingWith("E-JDBC-21").hasMessageContaining("2")
                .extracting("SQLState").isEqualTo("22023");
        assertThatThrownBy(() -> statement.setInt(3, 1)).hasMessageStartingWith("E-JDBC-23");
        assertThatThrownBy(() -> statement.setInt(0, 1)).hasMessageStartingWith("E-JDBC-23");
        statement.clearParameters();
        assertThatThrownBy(statement::addBatch).hasMessageStartingWith("E-JDBC-21");
        for (final ThrowingRunnable call : new ThrowingRunnable[] { () -> statement.execute("SELECT 1"),
            () -> statement.executeQuery("SELECT 1"), () -> statement.executeUpdate("SELECT 1"),
            () -> statement.executeLargeUpdate("SELECT 1"), () -> statement.addBatch("SELECT 1") }) {
            assertThatThrownBy(call::run).hasMessageStartingWith("E-JDBC-22").extracting("SQLState")
                    .isEqualTo("42809");
        }
        assertThat(statement.getMetaData()).isNull();
        final ParameterMetaData parameters = statement.getParameterMetaData();
        assertThat(parameters.getParameterCount()).isEqualTo(2);
        assertThat(parameters.getParameterMode(1)).isEqualTo(ParameterMetaData.parameterModeIn);
        assertThat(parameters.isNullable(1)).isEqualTo(ParameterMetaData.parameterNullableUnknown);
        assertThat(parameters.unwrap(DdcParameterMetaData.class)).isNotNull();
        assertThat(parameters.isWrapperFor(ParameterMetaData.class)).isTrue();
        assertThatThrownBy(() -> parameters.getParameterMode(3)).hasMessageStartingWith("E-JDBC-25");
        assertThatThrownBy(() -> parameters.unwrap(String.class)).isInstanceOf(SQLFeatureNotSupportedException.class);
    }

    @Test
    void leavesTheGatewayAloneWhenTheConnectionIsGone() throws SQLException {
        this.gateway.ok(PREPARED);
        final PreparedStatement statement = this.connection.prepareStatement("SELECT 1");
        this.gateway.close();
        final int sent = this.gateway.sent().size();
        statement.close();
        assertThat(this.gateway.sent()).hasSize(sent);
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws SQLException;
    }

    // [utest -> dsn~jdbc-driver-reconnects-only-between-statements~1]
    @Test
    void preparesAgainOnANewConnectionAndRefusesTheOldResult() throws SQLException {
        final ScriptedTransport first = new ScriptedTransport().loggedIn().ok(PREPARED).ok("{\"resultType\":"
                + "\"resultSet\",\"resultSet\":{\"resultSetHandle\":7,\"hasMore\":true,\"columns\":[{\"name\":"
                + "\"n\",\"dataType\":{\"type\":\"integer\"}}],\"rows\":[[1]]}}");
        final ScriptedTransport again = new ScriptedTransport().loggedIn().ok("{\"statementHandle\":4}").ok(UPDATED);
        final java.util.Iterator<ScriptedTransport> connections = java.util.List.of(first, again).iterator();
        final DdcConnection reconnecting = DdcConnection.open(settings("jdbc:ddc://gw/bank", login("teller", "s")),
                address -> connections.next());
        final PreparedStatement statement = reconnecting.prepareStatement("SELECT 1");
        final java.sql.ResultSet old = statement.executeQuery();
        assertThat(old.next()).isTrue();
        first.close();
        assertThat(statement.executeUpdate()).isEqualTo(1);
        assertThat(again.sent()).extracting(command -> command.path("command").asString())
                .containsExactly("login", "createPreparedStatement", "executePreparedStatement");
        assertThat(again.last().path("statementHandle").asInt()).isEqualTo(4);
    }

    @Test
    void runsALargeUpdateAndTakesAnObjectWithItsTypeAndScale() throws SQLException {
        this.gateway.ok(PREPARED).ok(UPDATED);
        final PreparedStatement statement = this.connection.prepareStatement(
                "UPDATE account_state SET balance = ? WHERE account_id = 'A-1'");
        statement.setObject(1, new BigDecimal("250.00"), java.sql.Types.NUMERIC, 2);
        assertThat(statement.executeLargeUpdate()).isEqualTo(1);
        assertThat(values().get(0).asString()).isEqualTo("250.00");
    }

    @Test
    void sendsNullDatesAndTimesAndRefusesALargeUpdateThatReturnsRows() throws SQLException {
        this.gateway.ok(PREPARED).ok("{\"resultType\":\"resultSet\",\"resultSet\":{\"resultSetHandle\":0,"
                + "\"hasMore\":false,\"columns\":[],\"rows\":[]}}");
        final PreparedStatement statement = this.connection.prepareStatement("SELECT ?, ?, ?");
        statement.setDate(1, null);
        statement.setTime(2, null);
        statement.setTimestamp(3, null);
        assertThatThrownBy(statement::executeLargeUpdate).isInstanceOf(SQLException.class);
        assertThat(values()).allSatisfy(value -> assertThat(value.isNull()).isTrue()).hasSize(3);
    }
}

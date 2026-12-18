package net.skycomposer.sgc.jdbc;

import static net.skycomposer.sgc.jdbc.SgcConnectionTest.login;
import static net.skycomposer.sgc.jdbc.SgcConnectionTest.settings;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Statement;

import org.junit.jupiter.api.Test;

class SgcStatementTest {
    static final String BALANCES = "{\"resultType\":\"resultSet\",\"resultSet\":{\"resultSetHandle\":7,\"hasMore\":true,"
            + "\"columns\":[{\"name\":\"balance\",\"type\":\"NUMERIC\",\"typeName\":\"numeric\",\"precision\":10,"
            + "\"scale\":2,\"nullable\":true}],\"rows\":[[250.00],[75.00]]}}";
    static final String FULL = "{\"resultSet\":{\"resultSetHandle\":7,\"hasMore\":true,\"columns\":[],"
            + "\"rows\":[[1.00],[2.00]]}}";
    static final String REST = "{\"resultSet\":{\"resultSetHandle\":0,\"hasMore\":false,\"columns\":[],"
            + "\"rows\":[[10.50]]}}";

    private ScriptedTransport gateway;

    private SgcConnection connect(final String url) throws SQLException {
        this.gateway = new ScriptedTransport().loggedIn();
        return SgcConnection.open(settings(url, login("teller", "secret")), this.gateway);
    }

    @Test
    void readsAResultInChunks() throws SQLException {
        final SgcConnection connection = connect("jdbc:sgc://gw/bank?defaultRowFetchSize=2");
        this.gateway.ok(BALANCES).ok(REST);
        final Statement statement = connection.createStatement();
        final ResultSet rows = statement.executeQuery("SELECT balance FROM account_state");
        assertThat(this.gateway.last().path("sqlText").asString()).isEqualTo("SELECT balance FROM account_state");
        assertThat(this.gateway.last().path("fetchSize").asInt()).isEqualTo(2);
        assertThat(rows.next()).isTrue();
        assertThat(rows.getBigDecimal(1)).isEqualByComparingTo("250.00");
        assertThat(rows.next()).isTrue();
        assertThat(rows.next()).isTrue();
        assertThat(this.gateway.last().path("command").asString()).isEqualTo("fetch");
        assertThat(this.gateway.last().path("resultSetHandle").asInt()).isEqualTo(7);
        assertThat(this.gateway.last().path("numRows").asInt()).isEqualTo(2);
        assertThat(rows.getString("balance")).isEqualTo("10.50");
        assertThat(rows.next()).isFalse();
        assertThat(rows.next()).isFalse();
        assertThat(statement.getResultSet()).isSameAs(rows);
        assertThat(rows.getStatement()).isSameAs(statement);
        statement.close();
        assertThat(rows.isClosed()).isTrue();
        assertThat(this.gateway.sent()).hasSize(4);
    }

    @Test
    void givesTheGatewaysWarningsOfTheLastRunAndClearsThem() throws SQLException {
        final SgcConnection connection = connect("jdbc:sgc://gw/bank");
        this.gateway.warned("{\"resultType\":\"rowCount\",\"rowCount\":0}", "W-SGC-96: one", "W-SGC-96: two").ok("{\"resultType\":\"rowCount\",\"rowCount\":0}");
        final Statement statement = connection.createStatement();
        assertThat(statement.executeUpdate("/* sgc: async */ INSERT INTO t VALUES (1)")).isZero();
        assertThat(statement.getWarnings().getMessage()).isEqualTo("W-SGC-96: one");
        assertThat(statement.getWarnings().getSQLState()).isEqualTo("01000");
        assertThat(statement.getWarnings().getNextWarning().getMessage()).isEqualTo("W-SGC-96: two");
        statement.clearWarnings();
        assertThat((Object) statement.getWarnings()).isNull();
        statement.executeUpdate("INSERT INTO t VALUES (2)");
        assertThat((Object) statement.getWarnings()).isNull();
        assertThat((Object) connection.getWarnings()).isNull();
    }

    // [utest -> dsn~result-chunks-travel-ahead-of-fetches~1]
    @Test
    void keepsFetchesOnTheirWayButNotPastTheMaximumRows() throws SQLException {
        final SgcConnection connection = connect("jdbc:sgc://gw/bank?defaultRowFetchSize=2");
        this.gateway.ok(BALANCES).ok(FULL).ok(FULL).ok(null).ok(BALANCES).ok(FULL);
        final Statement statement = connection.createStatement();
        final ResultSet rows = statement.executeQuery("SELECT balance FROM account_state");
        assertThat(rows.next()).isTrue();
        assertThat(commands()).containsExactly("execute", "fetch", "fetch");
        rows.close();
        assertThat(commands()).containsExactly("execute", "fetch", "fetch", "closeResultSet");
        statement.setMaxRows(3);
        final ResultSet limited = statement.executeQuery("SELECT balance FROM account_state");
        assertThat(limited.next()).isTrue();
        assertThat(commands().subList(4, commands().size())).containsExactly("execute", "fetch");
    }

    @Test
    void fetchesOneChunkAtATimeWithoutFetchesAhead() throws SQLException {
        final SgcConnection connection = connect("jdbc:sgc://gw/bank?defaultRowFetchSize=2&fetchesAhead=0");
        this.gateway.ok(BALANCES).ok(REST);
        final ResultSet rows = connection.createStatement().executeQuery("SELECT balance FROM account_state");
        assertThat(rows.next()).isTrue();
        assertThat(commands()).containsExactly("execute");
        assertThat(rows.next()).isTrue();
        assertThat(rows.next()).isTrue();
        assertThat(rows.next()).isFalse();
        assertThat(commands()).containsExactly("execute", "fetch");
    }

    @Test
    void closesWithoutAnErrorWhenAFetchOnItsWayWasRefused() throws SQLException {
        final SgcConnection connection = connect("jdbc:sgc://gw/bank?defaultRowFetchSize=2");
        this.gateway.ok(BALANCES).error("57014", "canceled").ok(FULL);
        final ResultSet rows = connection.createStatement().executeQuery("SELECT balance FROM account_state");
        assertThat(rows.next()).isTrue();
        rows.close();
        assertThat(rows.isClosed()).isTrue();
        assertThat(commands()).containsExactly("execute", "fetch", "fetch");
    }

    private java.util.List<String> commands() {
        return this.gateway.sent().stream().skip(1).map(command -> command.path("command").asString()).toList();
    }

    @Test
    void closesAnUnfinishedResultAtTheGateway() throws SQLException {
        final SgcConnection connection = connect("jdbc:sgc://gw/bank");
        this.gateway.ok(BALANCES).ok(null).ok("{\"resultType\":\"rowCount\",\"rowCount\":3}");
        final Statement statement = connection.createStatement();
        statement.executeQuery("SELECT balance FROM account_state");
        assertThat(statement.executeUpdate("UPDATE account_state SET balance = 0")).isEqualTo(3);
        assertThat(this.gateway.sent().get(2).path("command").asString()).isEqualTo("closeResultSet");
        assertThat(this.gateway.sent().get(2).path("resultSetHandle").asInt()).isEqualTo(7);
        assertThat(this.gateway.sent().get(1).path("fetchSize").asInt()).isEqualTo(SgcStatement.DEFAULT_FETCH_SIZE);
        assertThat(statement.getUpdateCount()).isEqualTo(3);
        assertThat(statement.getLargeUpdateCount()).isEqualTo(3);
        assertThat(statement.getResultSet()).isNull();
    }

    @Test
    void stopsAtTheMaximumRows() throws SQLException {
        final SgcConnection connection = connect("jdbc:sgc://gw/bank");
        this.gateway.ok(BALANCES).ok(null);
        final Statement statement = connection.createStatement();
        statement.setMaxRows(1);
        final ResultSet rows = statement.executeQuery("SELECT balance FROM account_state");
        assertThat(rows.next()).isTrue();
        assertThat(rows.next()).isFalse();
        assertThat(this.gateway.last().path("command").asString()).isEqualTo("closeResultSet");
        assertThat(statement.getMaxRows()).isEqualTo(1);
        statement.setLargeMaxRows(5);
        assertThat(statement.getLargeMaxRows()).isEqualTo(5);
    }

    @Test
    void refusesTheWrongKindOfResultAsPostgresqlsDriverDoes() throws SQLException {
        final SgcConnection connection = connect("jdbc:sgc://gw/bank");
        this.gateway.ok("{\"resultType\":\"rowCount\",\"rowCount\":1}").ok(BALANCES).ok(null);
        final Statement statement = connection.createStatement();
        assertThatThrownBy(() -> statement.executeQuery("INSERT INTO t VALUES (1)")).hasMessageStartingWith("E-JDBC-18")
                .extracting("SQLState").isEqualTo("02000");
        assertThatThrownBy(() -> statement.executeUpdate("SELECT 1")).hasMessageStartingWith("E-JDBC-19")
                .extracting("SQLState").isEqualTo("0100E");
    }

    @Test
    void runsABatch() throws SQLException {
        final SgcConnection connection = connect("jdbc:sgc://gw/bank");
        this.gateway.ok("{\"rowCounts\":[1,2]}");
        final Statement statement = connection.createStatement();
        assertThat(statement.executeBatch()).isEmpty();
        statement.addBatch("INSERT INTO t VALUES (1)");
        statement.addBatch("UPDATE t SET a = 2");
        assertThat(statement.executeBatch()).containsExactly(1, 2);
        assertThat(this.gateway.last().path("sqlTexts")).hasSize(2);
        statement.addBatch("DELETE FROM t");
        statement.clearBatch();
        assertThat(statement.executeLargeBatch()).isEmpty();
    }

    @Test
    void passesTheDatabasesErrorOnUnchanged() throws SQLException {
        final SgcConnection connection = connect("jdbc:sgc://gw/bank");
        this.gateway.error("42501", "ERROR: permission denied for table account_state");
        final Statement statement = connection.createStatement();
        assertThatThrownBy(() -> statement.execute("INSERT INTO account_state VALUES (1)"))
                .isExactlyInstanceOf(SQLException.class).hasMessage("ERROR: permission denied for table account_state")
                .extracting("SQLState").isEqualTo("42501");
    }

    @Test
    void cancelsFromAnotherThreadAndTimesOut() throws Exception {
        final SgcConnection connection = connect("jdbc:sgc://gw/bank");
        this.gateway.ok(null).ok("{\"resultType\":\"rowCount\",\"rowCount\":0}");
        final Statement statement = connection.createStatement();
        statement.cancel();
        assertThat(this.gateway.last().path("command").asString()).isEqualTo("cancel");
        statement.setQueryTimeout(30);
        assertThat(statement.getQueryTimeout()).isEqualTo(30);
        assertThat(statement.execute("UPDATE t SET a = 1")).isFalse();
    }

    @Test
    void keepsItsSettingsAndRefusesUseAfterClose() throws SQLException {
        final SgcConnection connection = connect("jdbc:sgc://gw/bank");
        final Statement statement = connection.createStatement();
        statement.setFetchSize(10);
        assertThat(statement.getFetchSize()).isEqualTo(10);
        assertThatThrownBy(() -> statement.setFetchSize(-1)).hasMessageStartingWith("E-JDBC-20");
        statement.setMaxFieldSize(5);
        assertThat(statement.getMaxFieldSize()).isZero();
        statement.setEscapeProcessing(false);
        statement.setFetchDirection(ResultSet.FETCH_FORWARD);
        assertThatThrownBy(() -> statement.setFetchDirection(ResultSet.FETCH_REVERSE))
                .isInstanceOf(SQLFeatureNotSupportedException.class);
        assertThat(statement.getFetchDirection()).isEqualTo(ResultSet.FETCH_FORWARD);
        assertThat(statement.getResultSetConcurrency()).isEqualTo(ResultSet.CONCUR_READ_ONLY);
        assertThat(statement.getResultSetType()).isEqualTo(ResultSet.TYPE_FORWARD_ONLY);
        assertThat(statement.getResultSetHoldability()).isEqualTo(ResultSet.HOLD_CURSORS_OVER_COMMIT);
        assertThat((Object) statement.getWarnings()).isNull();
        statement.clearWarnings();
        statement.closeOnCompletion();
        assertThat(statement.isCloseOnCompletion()).isTrue();
        statement.setPoolable(true);
        assertThat(statement.isPoolable()).isTrue();
        assertThat(statement.getMoreResults()).isFalse();
        assertThat(statement.getMoreResults(Statement.CLOSE_CURRENT_RESULT)).isFalse();
        assertThat(statement.getConnection()).isSameAs(connection);
        assertThat(statement.unwrap(SgcStatement.class)).isSameAs(statement);
        assertThat(statement.isWrapperFor(Statement.class)).isTrue();
        assertThatThrownBy(() -> statement.unwrap(String.class)).isInstanceOf(SQLFeatureNotSupportedException.class);
        statement.close();
        statement.close();
        assertThat(statement.isClosed()).isTrue();
        assertThatThrownBy(() -> statement.execute("SELECT 1")).hasMessageStartingWith("E-JDBC-17")
                .extracting("SQLState").isEqualTo("55000");
    }
}

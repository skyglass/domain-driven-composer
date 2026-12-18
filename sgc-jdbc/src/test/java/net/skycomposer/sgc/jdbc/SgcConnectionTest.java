package net.skycomposer.sgc.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class SgcConnectionTest {
    private static final String ATTRIBUTES = "{\"attributes\":{\"autocommit\":true,\"currentSchema\":\"public\"}}";

    static ConnectionSettings settings(final String url, final Properties info) throws SQLException {
        return ConnectionSettings.parse(url, info);
    }

    static Properties login(final String user, final String password) {
        final Properties properties = new Properties();
        properties.setProperty("user", user);
        properties.setProperty("password", password);
        return properties;
    }

    @Test
    void logsInWithThePasswordAndNamesTheApplication() throws SQLException {
        final ScriptedTransport gateway = new ScriptedTransport().loggedIn();
        try (SgcConnection connection = SgcConnection.open(settings("jdbc:sgc://gw/bank?ApplicationName=bank-app",
                login("teller", "secret")), gateway)) {
            final JsonNode sent = gateway.sent().get(0);
            assertThat(sent.path("command").asString()).isEqualTo("login");
            assertThat(sent.path("protocolVersion").asInt()).isEqualTo(GatewaySession.PROTOCOL_VERSION);
            assertThat(sent.path("database").asString()).isEqualTo("bank");
            assertThat(sent.path("user").asString()).isEqualTo("teller");
            assertThat(sent.path("password").asString()).isEqualTo("secret");
            assertThat(sent.path("clientName").asString()).isEqualTo("bank-app");
            assertThat(sent.path("driverName").asString()).startsWith(SgcDriver.NAME);
            assertThat(connection.getClientInfo("ApplicationName")).isEqualTo("bank-app");
            assertThat(connection.session().loginAnswer().path("provider").asString()).isEqualTo("postgresql");
        }
        assertThat(gateway.last().path("command").asString()).isEqualTo("disconnect");
    }

    @Test
    void logsInWithATokenOrAClientSecret() throws SQLException {
        final Properties token = login("bank-app", "");
        token.setProperty("accessToken", "t-1");
        final ScriptedTransport tokenGateway = new ScriptedTransport().loggedIn();
        SgcConnection.open(settings("jdbc:sgc://gw/bank", token), tokenGateway);
        assertThat(tokenGateway.sent().get(0).path("accessToken").asString()).isEqualTo("t-1");
        assertThat(tokenGateway.sent().get(0).has("password")).isFalse();
        final ScriptedTransport secretGateway = new ScriptedTransport().loggedIn();
        SgcConnection.open(settings("jdbc:sgc://gw/bank?login=client-secret", login("bank-app", "s-1")),
                secretGateway);
        assertThat(secretGateway.sent().get(0).path("clientId").asString()).isEqualTo("bank-app");
        assertThat(secretGateway.sent().get(0).path("clientSecret").asString()).isEqualTo("s-1");
        assertThat(secretGateway.sent().get(0).has("user")).isFalse();
    }

    @Test
    void passesARefusedLoginOnAndClosesTheConnection() throws SQLException {
        final ScriptedTransport gateway = new ScriptedTransport().error("28P01", "password authentication failed");
        final ConnectionSettings settings = settings("jdbc:sgc://gw/bank", login("teller", "wrong"));
        assertThatThrownBy(() -> SgcConnection.open(settings, gateway)).isInstanceOf(SQLException.class)
                .hasMessage("password authentication failed").extracting("SQLState").isEqualTo("28P01");
        assertThat(gateway.isOpen()).isFalse();
    }

    @Test
    void setsTheSchemaAndReadOnlyOfTheUrlAtTheStart() throws SQLException {
        final ScriptedTransport gateway = new ScriptedTransport().loggedIn().ok(ATTRIBUTES);
        final SgcConnection connection = SgcConnection.open(settings("jdbc:sgc://gw/bank?currentSchema=accounts"
                + "&readOnly=true", login("teller", "secret")), gateway);
        assertThat(gateway.last().path("attributes").path("currentSchema").asString()).isEqualTo("accounts");
        assertThat(gateway.last().path("attributes").path("readOnly").asBoolean()).isTrue();
        assertThat(connection.isReadOnly()).isTrue();
    }

    @Test
    void closesTheConnectionWhenTheUrlsSettingIsRefused() throws SQLException {
        final ScriptedTransport gateway = new ScriptedTransport().loggedIn().error("3F000", "no schema")
                .ok(null);
        final ConnectionSettings settings = settings("jdbc:sgc://gw/bank?currentSchema=none", login("t", "s"));
        assertThatThrownBy(() -> SgcConnection.open(settings, gateway)).hasMessage("no schema");
        assertThat(gateway.last().path("command").asString()).isEqualTo("disconnect");
    }

    @Test
    void switchesAutocommitAndCommitsOrRollsBackOnlyItsOwnTransactions() throws SQLException {
        final ScriptedTransport gateway = new ScriptedTransport().loggedIn().ok(ATTRIBUTES).ok(null).ok(null)
                .ok(ATTRIBUTES);
        final SgcConnection connection = SgcConnection.open(settings("jdbc:sgc://gw/bank", login("t", "s")), gateway);
        connection.commit();
        connection.rollback();
        assertThat(gateway.sent()).hasSize(1);
        connection.setAutoCommit(true);
        assertThat(gateway.sent()).hasSize(1);
        connection.setAutoCommit(false);
        assertThat(connection.getAutoCommit()).isFalse();
        connection.commit();
        connection.rollback();
        assertThat(gateway.sent()).extracting(sent -> sent.path("command").asString()).containsExactly("login",
                "setAttributes", "commit", "rollback");
        connection.setAutoCommit(true);
        assertThat(gateway.last().path("attributes").path("autocommit").asBoolean()).isTrue();
    }

    @Test
    void givesTheWarningsOfACommitUntilTheyAreCleared() throws SQLException {
        final ScriptedTransport gateway = new ScriptedTransport().loggedIn().ok(ATTRIBUTES)
                .warned(null, "W-SGC-96: committed").warned(null, "W-SGC-97: dead letter");
        final SgcConnection connection = SgcConnection.open(settings("jdbc:sgc://gw/bank", login("t", "s")), gateway);
        connection.setAutoCommit(false);
        connection.commit();
        assertThat(connection.getWarnings().getMessage()).isEqualTo("W-SGC-96: committed");
        connection.commit();
        assertThat(connection.getWarnings().getNextWarning().getMessage()).isEqualTo("W-SGC-97: dead letter");
        connection.clearWarnings();
        assertThat((Object) connection.getWarnings()).isNull();
    }

    @Test
    void readsAndSetsTheSchemaAndReadOnly() throws SQLException {
        final ScriptedTransport gateway = new ScriptedTransport().loggedIn().ok(ATTRIBUTES).ok(ATTRIBUTES)
                .ok("{\"attributes\":{\"currentSchema\":null}}").ok(ATTRIBUTES);
        final SgcConnection connection = SgcConnection.open(settings("jdbc:sgc://gw/bank", login("t", "s")), gateway);
        assertThat(connection.getSchema()).isEqualTo("public");
        connection.setSchema("accounts");
        assertThat(gateway.last().path("attributes").path("currentSchema").asString()).isEqualTo("accounts");
        assertThat(connection.getSchema()).isNull();
        connection.setReadOnly(true);
        connection.setReadOnly(true);
        assertThat(gateway.sent()).hasSize(5);
        assertThat(connection.isReadOnly()).isTrue();
    }

    @Test
    void answersWhatTheDatabasesOwnDriverAnswers() throws SQLException {
        final ScriptedTransport gateway = new ScriptedTransport().loggedIn();
        final SgcConnection connection = SgcConnection.open(settings("jdbc:sgc://gw/bank", login("t", "s")), gateway);
        assertThat(connection.getCatalog()).isEqualTo("bank");
        connection.setCatalog("other");
        assertThat(connection.nativeSQL("SELECT 1")).isEqualTo("SELECT 1");
        assertThat(connection.getTransactionIsolation()).isEqualTo(Connection.TRANSACTION_READ_COMMITTED);
        connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
        assertThatThrownBy(() -> connection.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE))
                .isInstanceOf(SQLFeatureNotSupportedException.class).hasMessageStartingWith("E-JDBC-1");
        assertThat(connection.getHoldability()).isEqualTo(ResultSet.HOLD_CURSORS_OVER_COMMIT);
        connection.setHoldability(ResultSet.HOLD_CURSORS_OVER_COMMIT);
        assertThatThrownBy(() -> connection.setHoldability(ResultSet.CLOSE_CURSORS_AT_COMMIT))
                .isInstanceOf(SQLFeatureNotSupportedException.class);
        assertThat((Object) connection.getWarnings()).isNull();
        connection.clearWarnings();
        assertThat(connection.getTypeMap()).isEmpty();
        assertThat(connection.getNetworkTimeout()).isZero();
        assertThat(connection.unwrap(SgcConnection.class)).isSameAs(connection);
        assertThat(connection.isWrapperFor(Connection.class)).isTrue();
        assertThatThrownBy(() -> connection.unwrap(String.class)).isInstanceOf(SQLFeatureNotSupportedException.class);
        assertThatThrownBy(() -> connection.createStatement(ResultSet.TYPE_SCROLL_INSENSITIVE,
                ResultSet.CONCUR_READ_ONLY)).isInstanceOf(SQLFeatureNotSupportedException.class);
        assertThatThrownBy(() -> connection.prepareStatement("SELECT 1", ResultSet.TYPE_FORWARD_ONLY,
                ResultSet.CONCUR_UPDATABLE)).isInstanceOf(SQLFeatureNotSupportedException.class);
        assertThatThrownBy(connection::createBlob).isInstanceOf(SQLFeatureNotSupportedException.class);
    }

    @Test
    void keepsTheClientInfo() throws SQLException {
        final SgcConnection connection = SgcConnection.open(settings("jdbc:sgc://gw/bank", login("t", "s")),
                new ScriptedTransport().loggedIn());
        connection.setClientInfo("ApplicationName", "other");
        final Properties more = new Properties();
        more.setProperty("ClientUser", "ben");
        connection.setClientInfo(more);
        assertThat(connection.getClientInfo()).containsEntry("ApplicationName", "other").containsEntry("ClientUser",
                "ben");
    }

    @Test
    void checksThatItIsValidAndRefusesUseAfterClose() throws SQLException {
        final ScriptedTransport gateway = new ScriptedTransport().loggedIn().ok(ATTRIBUTES).error("08006", "gone");
        final SgcConnection connection = SgcConnection.open(settings("jdbc:sgc://gw/bank", login("t", "s")), gateway);
        assertThat(connection.isValid(1)).isTrue();
        assertThat(connection.isValid(1)).isFalse();
        assertThatThrownBy(() -> connection.isValid(-1)).hasMessageStartingWith("E-JDBC-10");
        connection.close();
        connection.close();
        assertThat(connection.isClosed()).isTrue();
        assertThat(connection.isValid(0)).isFalse();
        assertThatThrownBy(connection::createStatement).hasMessageStartingWith("E-JDBC-8").extracting("SQLState")
                .isEqualTo("08003");
        assertThatThrownBy(connection::getMetaData).hasMessageStartingWith("E-JDBC-8");
    }

    @Test
    void abortsWithAnExecutor() throws SQLException {
        final SgcConnection connection = SgcConnection.open(settings("jdbc:sgc://gw/bank", login("t", "s")),
                new ScriptedTransport().loggedIn().ok(null));
        assertThatThrownBy(() -> connection.abort(null)).hasMessageStartingWith("E-JDBC-9");
        connection.abort(Runnable::run);
        assertThat(connection.isClosed()).isTrue();
    }

    @Test
    void takesForwardOnlyReadOnlyStatementsInEveryOverloadAndRefusesOthers() throws SQLException {
        final ScriptedTransport gateway = new ScriptedTransport().loggedIn().ok("{\"statementHandle\":1}")
                .ok("{\"statementHandle\":2}");
        final Connection connection = SgcConnection.open(settings("jdbc:sgc://gw/bank", login("teller", "s")), gateway);
        assertThat(connection.createStatement(ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY,
                ResultSet.HOLD_CURSORS_OVER_COMMIT)).isNotNull();
        assertThat(connection.prepareStatement("SELECT 1", ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY,
                ResultSet.HOLD_CURSORS_OVER_COMMIT)).isNotNull();
        assertThatThrownBy(() -> connection.createStatement(ResultSet.TYPE_SCROLL_INSENSITIVE,
                ResultSet.CONCUR_READ_ONLY)).isInstanceOf(SQLFeatureNotSupportedException.class);
        assertThatThrownBy(() -> connection.prepareStatement("SELECT 1", ResultSet.TYPE_FORWARD_ONLY,
                ResultSet.CONCUR_UPDATABLE)).isInstanceOf(SQLFeatureNotSupportedException.class);
    }
}

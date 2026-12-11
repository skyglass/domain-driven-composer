package io.github.skyglass.ddc.jdbc;

import static io.github.skyglass.ddc.jdbc.DdcConnectionTest.login;
import static io.github.skyglass.ddc.jdbc.DdcConnectionTest.settings;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.RowIdLifetime;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DdcDatabaseMetaDataTest {
    private static final String SCHEMAS = "{\"resultSet\":{\"resultSetHandle\":0,\"hasMore\":false,\"columns\":["
            + "{\"name\":\"TABLE_SCHEM\",\"type\":\"VARCHAR\",\"typeName\":\"text\"},"
            + "{\"name\":\"TABLE_CATALOG\",\"type\":\"VARCHAR\",\"typeName\":\"text\"}],"
            + "\"rows\":[[\"accounts\",\"bank\"],[\"public\",\"bank\"]]}}";

    private ScriptedTransport gateway;
    private DdcConnection connection;
    private DatabaseMetaData metadata;

    @BeforeEach
    void connect() throws SQLException {
        this.gateway = new ScriptedTransport().loggedIn();
        this.connection = DdcConnection.open(settings("jdbc:ddc://gw/bank?ApplicationName=bank-app",
                login("analyst", "secret")), this.gateway);
        this.metadata = this.connection.getMetaData();
    }

    @Test
    void answersThePlainValuesAsPostgresqlsDriverRecordedThem() throws SQLException {
        assertThat(this.metadata.getDatabaseProductName()).isEqualTo("PostgreSQL");
        assertThat(this.metadata.getDatabaseMajorVersion()).isEqualTo(18);
        assertThat(this.metadata.getIdentifierQuoteString()).isEqualTo("\"");
        assertThat(this.metadata.supportsTransactions()).isTrue();
        assertThat(this.metadata.getMaxConnections()).isPositive();
        assertThat(this.metadata.getSQLKeywords()).isNotBlank();
        for (final String method : RecordedDatabaseMetaData.METHODS) {
            final Method plain = method(method);
            assertThat(invoke(plain)).as(method).isNotNull();
        }
    }

    @Test
    void answersFromTheConnectionAndTheDriver() throws SQLException {
        assertThat(this.metadata.getURL()).isEqualTo("jdbc:ddc://gw/bank?ApplicationName=bank-app");
        assertThat(this.metadata.getUserName()).isEqualTo("analyst");
        assertThat(this.metadata.getDriverName()).isEqualTo(DdcDriver.NAME);
        assertThat(this.metadata.getDriverVersion()).isEqualTo(DdcDriver.VERSION);
        assertThat(this.metadata.getDriverMajorVersion()).isEqualTo(DdcDriver.part(0));
        assertThat(this.metadata.getDriverMinorVersion()).isEqualTo(DdcDriver.part(1));
        assertThat(this.metadata.getConnection()).isSameAs(this.connection);
        assertThat(this.metadata.isReadOnly()).isFalse();
        assertThat(this.metadata.getRowIdLifetime()).isEqualTo(RowIdLifetime.ROWID_UNSUPPORTED);
        assertThat(this.metadata.supportsResultSetType(ResultSet.TYPE_FORWARD_ONLY)).isTrue();
        assertThat(this.metadata.supportsResultSetType(ResultSet.TYPE_SCROLL_INSENSITIVE)).isFalse();
        assertThat(this.metadata.supportsResultSetConcurrency(ResultSet.TYPE_FORWARD_ONLY,
                ResultSet.CONCUR_READ_ONLY)).isTrue();
        assertThat(this.metadata.supportsResultSetConcurrency(ResultSet.TYPE_FORWARD_ONLY,
                ResultSet.CONCUR_UPDATABLE)).isFalse();
        assertThat(this.metadata.supportsResultSetHoldability(ResultSet.HOLD_CURSORS_OVER_COMMIT)).isTrue();
        assertThat(this.metadata.supportsTransactionIsolationLevel(Connection.TRANSACTION_READ_COMMITTED)).isTrue();
        assertThat(this.metadata.supportsTransactionIsolationLevel(Connection.TRANSACTION_SERIALIZABLE)).isFalse();
        assertThat(this.metadata.supportsConvert(1, 2)).isFalse();
        final int type = ResultSet.TYPE_FORWARD_ONLY;
        assertThat(List.of(this.metadata.ownUpdatesAreVisible(type), this.metadata.ownDeletesAreVisible(type),
                this.metadata.ownInsertsAreVisible(type), this.metadata.othersUpdatesAreVisible(type),
                this.metadata.othersDeletesAreVisible(type), this.metadata.othersInsertsAreVisible(type),
                this.metadata.updatesAreDetected(type), this.metadata.deletesAreDetected(type),
                this.metadata.insertsAreDetected(type))).containsOnly(false);
        assertThat(this.metadata.unwrap(DdcDatabaseMetaData.class)).isSameAs(this.metadata);
        assertThat(this.metadata.isWrapperFor(DatabaseMetaData.class)).isTrue();
        assertThatThrownBy(() -> this.metadata.unwrap(String.class))
                .isInstanceOf(SQLFeatureNotSupportedException.class);
    }

    @Test
    void asksTheGatewayForSchemasTablesColumnsKeysAndTypes() throws SQLException {
        this.gateway.ok(SCHEMAS).ok(SCHEMAS).ok(SCHEMAS).ok(SCHEMAS).ok(SCHEMAS).ok(SCHEMAS);
        final ResultSet schemas = this.metadata.getSchemas();
        assertThat(this.gateway.last().path("command").asString()).isEqualTo("getMetadata");
        assertThat(this.gateway.last().path("metadataType").asString()).isEqualTo("schemas");
        assertThat(schemas.next()).isTrue();
        assertThat(schemas.getString("TABLE_SCHEM")).isEqualTo("accounts");
        this.metadata.getSchemas("bank", "acc%");
        assertThat(this.gateway.last().path("schemaPattern").asString()).isEqualTo("acc%");
        this.metadata.getTables("bank", "accounts", "account%", new String[] { "TABLE", "VIEW" });
        assertThat(this.gateway.last().path("metadataType").asString()).isEqualTo("tables");
        assertThat(this.gateway.last().path("tablePattern").asString()).isEqualTo("account%");
        assertThat(this.gateway.last().path("types")).hasSize(2);
        this.metadata.getColumns(null, "accounts", "account_state", "%");
        assertThat(this.gateway.last().path("metadataType").asString()).isEqualTo("columns");
        assertThat(this.gateway.last().has("catalog")).isFalse();
        assertThat(this.gateway.last().path("columnPattern").asString()).isEqualTo("%");
        this.metadata.getPrimaryKeys(null, "accounts", "account_state");
        assertThat(this.gateway.last().path("metadataType").asString()).isEqualTo("primaryKeys");
        assertThat(this.gateway.last().path("table").asString()).isEqualTo("account_state");
        this.metadata.getTypeInfo();
        assertThat(this.gateway.last().path("metadataType").asString()).isEqualTo("types");
    }

    @Test
    void answersTheNavigatorsOtherCallsWithoutTheGateway() throws SQLException {
        final ResultSet catalogs = this.metadata.getCatalogs();
        assertThat(catalogs.next()).isTrue();
        assertThat(catalogs.getString("TABLE_CAT")).isEqualTo("bank");
        final ResultSet types = this.metadata.getTableTypes();
        final List<String> names = new ArrayList<>();
        while (types.next()) {
            names.add(types.getString("TABLE_TYPE"));
        }
        assertThat(names).contains("TABLE", "VIEW");
        final ResultSet clientInfo = this.metadata.getClientInfoProperties();
        assertThat(clientInfo.next()).isTrue();
        assertThat(clientInfo.getString("NAME")).isEqualTo("ApplicationName");
        assertThat(this.gateway.sent()).hasSize(1);
    }

    /**
     * The calls of DatabaseMetaData that CloudBeaver's navigator and result grid make on a generic JDBC driver: each
     * answers a result set, empty where the gateway has nothing to describe (C2).
     */
    @Test
    void answersEveryCallCloudBeaversNavigatorMakesWithAResultSet() throws SQLException {
        final List<ResultSet> results = List.of(this.metadata.getCatalogs(), this.metadata.getTableTypes(),
                this.metadata.getProcedures(null, "accounts", "%"),
                this.metadata.getProcedureColumns(null, "accounts", "%", "%"),
                this.metadata.getFunctions(null, "accounts", "%"),
                this.metadata.getFunctionColumns(null, "accounts", "%", "%"),
                this.metadata.getIndexInfo(null, "accounts", "account_state", false, true),
                this.metadata.getImportedKeys(null, "accounts", "account_state"),
                this.metadata.getExportedKeys(null, "accounts", "account_state"),
                this.metadata.getCrossReference(null, "accounts", "a", null, "accounts", "b"),
                this.metadata.getBestRowIdentifier(null, "accounts", "account_state", DatabaseMetaData.bestRowSession,
                        true),
                this.metadata.getVersionColumns(null, "accounts", "account_state"),
                this.metadata.getColumnPrivileges(null, "accounts", "account_state", "%"),
                this.metadata.getTablePrivileges(null, "accounts", "%"),
                this.metadata.getUDTs(null, "accounts", "%", null),
                this.metadata.getSuperTypes(null, "accounts", "%"),
                this.metadata.getSuperTables(null, "accounts", "%"),
                this.metadata.getAttributes(null, "accounts", "%", "%"),
                this.metadata.getPseudoColumns(null, "accounts", "%", "%"));
        assertThat(results).isNotEmpty().allSatisfy(result -> assertThat(result.getMetaData().getColumnCount()).isPositive());
        assertThat(this.metadata.getIndexInfo(null, "accounts", "account_state", false, true).next()).isFalse();
        assertThat(this.metadata.getImportedKeys(null, "a", "b").getMetaData().getColumnName(1))
                .isEqualTo("PKTABLE_CAT");
        assertThat(this.gateway.sent()).hasSize(1);
    }

    @Test
    void refusesAProviderWithoutRecordedValues() throws SQLException {
        final ScriptedTransport other = new ScriptedTransport()
                .ok("{\"protocolVersion\":1,\"provider\":\"iceberg\",\"sessionId\":\"s-2\"}");
        final DdcConnection iceberg = DdcConnection.open(settings("jdbc:ddc://gw/lake", login("a", "s")), other);
        assertThatThrownBy(iceberg::getMetaData).hasMessageStartingWith("E-JDBC-26").hasMessageContaining("iceberg")
                .extracting("SQLState").isEqualTo("0A000");
    }

    private static Method method(final String name) {
        try {
            return DatabaseMetaData.class.getMethod(name);
        } catch (final NoSuchMethodException exception) {
            throw new AssertionError(name, exception);
        }
    }

    private Object invoke(final Method method) {
        try {
            return method.invoke(this.metadata);
        } catch (final ReflectiveOperationException exception) {
            throw new AssertionError(method.getName(), exception);
        }
    }
}

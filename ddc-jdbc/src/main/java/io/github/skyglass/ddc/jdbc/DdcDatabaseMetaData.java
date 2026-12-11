package io.github.skyglass.ddc.jdbc;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.RowIdLifetime;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

import io.github.skyglass.ddc.errors.ErrorMessage;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The database's metadata through the gateway: schemas, tables, columns, primary keys, and types from the provider's
 * {@code getMetadata}; the plain values as the database's own driver answers them (recorded); and empty results with
 * JDBC's columns for what the gateway does not describe, such as indexes and foreign keys, so that a tool's navigator
 * keeps working (C2, CloudBeaver).
 */
// [impl -> dsn~jdbc-driver-over-the-gateway-protocol~1]
final class DdcDatabaseMetaData extends RecordedDatabaseMetaData {
    private static final String CATALOG = "catalog";
    private static final String SCHEMA_PATTERN = "schemaPattern";
    private static final String TABLE_CAT = "TABLE_CAT";
    private static final String SPECIFIC_NAME = "SPECIFIC_NAME";
    private static final String REMARKS = "REMARKS";
    private static final String COLUMN_NAME = "COLUMN_NAME";
    private static final String TYPE_NAME = "TYPE_NAME";
    private static final String DATA_TYPE_TYPED = "DATA_TYPE:";
    private static final String NULLABLE_TYPED = "NULLABLE:";
    private static final String CHAR_OCTET_LENGTH_TYPED = "CHAR_OCTET_LENGTH:";
    private static final String ORDINAL_POSITION_TYPED = "ORDINAL_POSITION:";
    private static final String IS_NULLABLE = "IS_NULLABLE";
    private static final String TABLE_NAME = "TABLE_NAME";
    private static final String TABLE_SCHEM = "TABLE_SCHEM";
    private static final String COLUMN_SIZE_TYPED = "COLUMN_SIZE:";
    private static final String DECIMAL_DIGITS_TYPED = "DECIMAL_DIGITS:";
    private static final String TYPE_SCHEM = "TYPE_SCHEM";
    private static final String TYPE_CAT = "TYPE_CAT";
    private static final String VARCHAR = "VARCHAR";
    private static final String SMALLINT = "SMALLINT";
    private static final String INTEGER = "INTEGER";
    private static final String METADATA_TYPE = "metadataType";
    private final DdcConnection connection;
    private final Properties values;

    private DdcDatabaseMetaData(final DdcConnection connection, final Properties values) {
        super(values);
        this.connection = connection;
        this.values = values;
    }

    /**
     * @param connection the connection
     * @return its metadata, with the recorded values of the provider the gateway named at the login
     * @throws SQLException when the driver has no recorded values of that provider
     */
    static DdcDatabaseMetaData of(final DdcConnection connection) throws SQLException {
        return new DdcDatabaseMetaData(connection, recordedValues(connection.session().loginAnswer().path("provider")
                .asString(connection.settings().provider())));
    }

    private static Properties recordedValues(final String provider) throws SQLException {
        final String file = provider + "-database-metadata.properties";
        try (InputStream stream = DdcDatabaseMetaData.class.getResourceAsStream(file)) {
            if (stream == null) {
                throw new SQLException(ErrorMessage.error("E-JDBC-26")
                        .message("The driver has no recorded metadata of the provider {{provider}}.", provider)
                        .mitigation("Use a driver version that supports the provider.").toString(), "0A000");
            }
            final Properties values = new Properties();
            values.load(stream);
            return values;
        } catch (final IOException exception) {
            throw new SQLException(ErrorMessage.error("E-JDBC-27")
                    .message("The driver cannot read {{file}}: {{cause|uq}}.", file, exception.getMessage())
                    .mitigation("Check that the driver's jar is complete.").toString(), "58030", exception);
        }
    }

    @Override
    String recorded(final Properties values, final String method) throws SQLException {
        final String value = values.getProperty(method);
        if (value == null) {
            throw Unsupported.feature("DatabaseMetaData." + method);
        }
        return value;
    }

    @Override
    public String getURL() {
        return this.connection.settings().url();
    }

    @Override
    public String getUserName() {
        return this.connection.settings().user();
    }

    @Override
    public boolean isReadOnly() throws SQLException {
        return this.connection.isReadOnly();
    }

    @Override
    public String getDriverName() {
        return DdcDriver.NAME;
    }

    @Override
    public String getDriverVersion() {
        return DdcDriver.VERSION;
    }

    @Override
    public int getDriverMajorVersion() {
        return DdcDriver.part(0);
    }

    @Override
    public int getDriverMinorVersion() {
        return DdcDriver.part(1);
    }

    @Override
    public Connection getConnection() {
        return this.connection;
    }

    @Override
    public RowIdLifetime getRowIdLifetime() {
        return RowIdLifetime.ROWID_UNSUPPORTED;
    }

    @Override
    public boolean supportsResultSetType(final int type) {
        return type == ResultSet.TYPE_FORWARD_ONLY;
    }

    @Override
    public boolean supportsResultSetConcurrency(final int type, final int concurrency) {
        return type == ResultSet.TYPE_FORWARD_ONLY && concurrency == ResultSet.CONCUR_READ_ONLY;
    }

    @Override
    public boolean supportsResultSetHoldability(final int holdability) {
        return holdability == ResultSet.HOLD_CURSORS_OVER_COMMIT;
    }

    @Override
    public boolean supportsTransactionIsolationLevel(final int level) {
        return level == Connection.TRANSACTION_READ_COMMITTED;
    }

    @Override
    public boolean supportsConvert(final int fromType, final int toType) {
        return false;
    }

    @Override
    public boolean ownUpdatesAreVisible(final int type) {
        return false;
    }

    @Override
    public boolean ownDeletesAreVisible(final int type) {
        return false;
    }

    @Override
    public boolean ownInsertsAreVisible(final int type) {
        return false;
    }

    @Override
    public boolean othersUpdatesAreVisible(final int type) {
        return false;
    }

    @Override
    public boolean othersDeletesAreVisible(final int type) {
        return false;
    }

    @Override
    public boolean othersInsertsAreVisible(final int type) {
        return false;
    }

    @Override
    public boolean updatesAreDetected(final int type) {
        return false;
    }

    @Override
    public boolean deletesAreDetected(final int type) {
        return false;
    }

    @Override
    public boolean insertsAreDetected(final int type) {
        return false;
    }

    private ResultSet gateway(final ObjectNode command) throws SQLException {
        this.connection.open();
        return new DdcResultSet(null, this.connection.session(),
                this.connection.session().answer(command).path("resultSet"), DdcStatement.DEFAULT_FETCH_SIZE, 0);
    }

    private static ObjectNode metadata(final String type) {
        return Json.command("getMetadata").put(METADATA_TYPE, type);
    }

    private static void putText(final ObjectNode command, final String field, final String value) {
        if (value != null) {
            command.put(field, value);
        }
    }

    @Override
    public ResultSet getSchemas() throws SQLException {
        return getSchemas(null, null);
    }

    @Override
    public ResultSet getSchemas(final String catalog, final String schemaPattern) throws SQLException {
        final ObjectNode command = metadata("schemas");
        putText(command, CATALOG, catalog);
        putText(command, SCHEMA_PATTERN, schemaPattern);
        return gateway(command);
    }

    @Override
    public ResultSet getTables(final String catalog, final String schemaPattern, final String tablePattern,
            final String[] types) throws SQLException {
        final ObjectNode command = metadata("tables");
        putText(command, CATALOG, catalog);
        putText(command, SCHEMA_PATTERN, schemaPattern);
        putText(command, "tablePattern", tablePattern);
        if (types != null) {
            Arrays.stream(types).forEach(command.putArray("types")::add);
        }
        return gateway(command);
    }

    @Override
    public ResultSet getColumns(final String catalog, final String schemaPattern, final String tablePattern,
            final String columnPattern) throws SQLException {
        final ObjectNode command = metadata("columns");
        putText(command, CATALOG, catalog);
        putText(command, SCHEMA_PATTERN, schemaPattern);
        putText(command, "tablePattern", tablePattern);
        putText(command, "columnPattern", columnPattern);
        return gateway(command);
    }

    @Override
    public ResultSet getPrimaryKeys(final String catalog, final String schema, final String table)
            throws SQLException {
        final ObjectNode command = metadata("primaryKeys");
        putText(command, CATALOG, catalog);
        putText(command, "schema", schema);
        putText(command, "table", table);
        return gateway(command);
    }

    @Override
    public ResultSet getTypeInfo() throws SQLException {
        return gateway(metadata("types"));
    }

    @Override
    public ResultSet getCatalogs() throws SQLException {
        return held(List.of(List.of(this.connection.settings().database())), TABLE_CAT);
    }

    @Override
    public ResultSet getTableTypes() throws SQLException {
        final List<List<Object>> rows = Arrays.stream(recorded(this.values, "getTableTypes").split(","))
                .<List<Object>>map(type -> List.of(type.trim())).toList();
        return held(rows, "TABLE_TYPE");
    }

    @Override
    public ResultSet getClientInfoProperties() {
        return held(List.of(List.of("ApplicationName", 63, "", "The application's name in the database session")),
                "NAME", "MAX_LEN:" + INTEGER, "DEFAULT_VALUE", "DESCRIPTION");
    }

    @Override
    public ResultSet getProcedures(final String catalog, final String schemaPattern, final String procedurePattern) {
        return empty("PROCEDURE_CAT", "PROCEDURE_SCHEM", "PROCEDURE_NAME", "RESERVED1", "RESERVED2", "RESERVED3",
                REMARKS, "PROCEDURE_TYPE:" + SMALLINT, SPECIFIC_NAME);
    }

    @Override
    public ResultSet getProcedureColumns(final String catalog, final String schemaPattern,
            final String procedurePattern, final String columnPattern) {
        return empty("PROCEDURE_CAT", "PROCEDURE_SCHEM", "PROCEDURE_NAME", COLUMN_NAME, "COLUMN_TYPE:" + SMALLINT,
                DATA_TYPE_TYPED + INTEGER, TYPE_NAME, "PRECISION:" + INTEGER, "LENGTH:" + INTEGER, "SCALE:" + SMALLINT,
                "RADIX:" + SMALLINT, NULLABLE_TYPED + SMALLINT, REMARKS, "COLUMN_DEF", "SQL_DATA_TYPE:" + INTEGER,
                "SQL_DATETIME_SUB:" + INTEGER, CHAR_OCTET_LENGTH_TYPED + INTEGER, ORDINAL_POSITION_TYPED + INTEGER,
                IS_NULLABLE, SPECIFIC_NAME);
    }

    @Override
    public ResultSet getFunctions(final String catalog, final String schemaPattern, final String functionPattern) {
        return empty("FUNCTION_CAT", "FUNCTION_SCHEM", "FUNCTION_NAME", REMARKS, "FUNCTION_TYPE:" + SMALLINT,
                SPECIFIC_NAME);
    }

    @Override
    public ResultSet getFunctionColumns(final String catalog, final String schemaPattern,
            final String functionPattern, final String columnPattern) {
        return empty("FUNCTION_CAT", "FUNCTION_SCHEM", "FUNCTION_NAME", COLUMN_NAME, "COLUMN_TYPE:" + SMALLINT,
                DATA_TYPE_TYPED + INTEGER, TYPE_NAME, "PRECISION:" + INTEGER, "LENGTH:" + INTEGER, "SCALE:" + SMALLINT,
                "RADIX:" + SMALLINT, NULLABLE_TYPED + SMALLINT, REMARKS, CHAR_OCTET_LENGTH_TYPED + INTEGER,
                ORDINAL_POSITION_TYPED + INTEGER, IS_NULLABLE, SPECIFIC_NAME);
    }

    @Override
    public ResultSet getIndexInfo(final String catalog, final String schema, final String table,
            final boolean unique, final boolean approximate) {
        return empty(TABLE_CAT, TABLE_SCHEM, TABLE_NAME, "NON_UNIQUE:BOOLEAN", "INDEX_QUALIFIER", "INDEX_NAME",
                "TYPE:" + SMALLINT, ORDINAL_POSITION_TYPED + SMALLINT, COLUMN_NAME, "ASC_OR_DESC",
                "CARDINALITY:BIGINT", "PAGES:BIGINT", "FILTER_CONDITION");
    }

    private static ResultSet keys() {
        return empty("PKTABLE_CAT", "PKTABLE_SCHEM", "PKTABLE_NAME", "PKCOLUMN_NAME", "FKTABLE_CAT", "FKTABLE_SCHEM",
                "FKTABLE_NAME", "FKCOLUMN_NAME", "KEY_SEQ:" + SMALLINT, "UPDATE_RULE:" + SMALLINT,
                "DELETE_RULE:" + SMALLINT, "FK_NAME", "PK_NAME", "DEFERRABILITY:" + SMALLINT);
    }

    @Override
    public ResultSet getImportedKeys(final String catalog, final String schema, final String table) {
        return keys();
    }

    @Override
    public ResultSet getExportedKeys(final String catalog, final String schema, final String table) {
        return keys();
    }

    @Override
    public ResultSet getCrossReference(final String parentCatalog, final String parentSchema,
            final String parentTable, final String foreignCatalog, final String foreignSchema,
            final String foreignTable) {
        return keys();
    }

    @Override
    public ResultSet getBestRowIdentifier(final String catalog, final String schema, final String table,
            final int scope, final boolean nullable) {
        return empty("SCOPE:" + SMALLINT, COLUMN_NAME, DATA_TYPE_TYPED + INTEGER, TYPE_NAME, COLUMN_SIZE_TYPED + INTEGER,
                "BUFFER_LENGTH:" + INTEGER, DECIMAL_DIGITS_TYPED + SMALLINT, "PSEUDO_COLUMN:" + SMALLINT);
    }

    @Override
    public ResultSet getVersionColumns(final String catalog, final String schema, final String table) {
        return empty("SCOPE:" + SMALLINT, COLUMN_NAME, DATA_TYPE_TYPED + INTEGER, TYPE_NAME, COLUMN_SIZE_TYPED + INTEGER,
                "BUFFER_LENGTH:" + INTEGER, DECIMAL_DIGITS_TYPED + SMALLINT, "PSEUDO_COLUMN:" + SMALLINT);
    }

    @Override
    public ResultSet getColumnPrivileges(final String catalog, final String schema, final String table,
            final String columnPattern) {
        return empty(TABLE_CAT, TABLE_SCHEM, TABLE_NAME, COLUMN_NAME, "GRANTOR", "GRANTEE", "PRIVILEGE",
                "IS_GRANTABLE");
    }

    @Override
    public ResultSet getTablePrivileges(final String catalog, final String schemaPattern,
            final String tablePattern) {
        return empty(TABLE_CAT, TABLE_SCHEM, TABLE_NAME, "GRANTOR", "GRANTEE", "PRIVILEGE", "IS_GRANTABLE");
    }

    @Override
    public ResultSet getUDTs(final String catalog, final String schemaPattern, final String typePattern,
            final int[] types) {
        return empty(TYPE_CAT, TYPE_SCHEM, TYPE_NAME, "CLASS_NAME", DATA_TYPE_TYPED + INTEGER, REMARKS,
                "BASE_TYPE:" + SMALLINT);
    }

    @Override
    public ResultSet getSuperTypes(final String catalog, final String schemaPattern, final String typePattern) {
        return empty(TYPE_CAT, TYPE_SCHEM, TYPE_NAME, "SUPERTYPE_CAT", "SUPERTYPE_SCHEM", "SUPERTYPE_NAME");
    }

    @Override
    public ResultSet getSuperTables(final String catalog, final String schemaPattern, final String tablePattern) {
        return empty(TABLE_CAT, TABLE_SCHEM, TABLE_NAME, "SUPERTABLE_NAME");
    }

    @Override
    public ResultSet getAttributes(final String catalog, final String schemaPattern, final String typePattern,
            final String attributePattern) {
        return empty(TYPE_CAT, TYPE_SCHEM, TYPE_NAME, "ATTR_NAME", DATA_TYPE_TYPED + INTEGER, "ATTR_TYPE_NAME",
                "ATTR_SIZE:" + INTEGER, DECIMAL_DIGITS_TYPED + INTEGER, "NUM_PREC_RADIX:" + INTEGER,
                NULLABLE_TYPED + INTEGER, REMARKS, "ATTR_DEF", "SQL_DATA_TYPE:" + INTEGER,
                "SQL_DATETIME_SUB:" + INTEGER, CHAR_OCTET_LENGTH_TYPED + INTEGER, ORDINAL_POSITION_TYPED + INTEGER,
                IS_NULLABLE, "SCOPE_CATALOG", "SCOPE_SCHEMA", "SCOPE_TABLE", "SOURCE_DATA_TYPE:" + SMALLINT);
    }

    @Override
    public ResultSet getPseudoColumns(final String catalog, final String schemaPattern, final String tablePattern,
            final String columnPattern) {
        return empty(TABLE_CAT, TABLE_SCHEM, TABLE_NAME, COLUMN_NAME, DATA_TYPE_TYPED + INTEGER,
                COLUMN_SIZE_TYPED + INTEGER, DECIMAL_DIGITS_TYPED + INTEGER, "NUM_PREC_RADIX:" + INTEGER,
                "COLUMN_USAGE", REMARKS, CHAR_OCTET_LENGTH_TYPED + INTEGER, IS_NULLABLE);
    }

    private static ResultSet empty(final String... columns) {
        return held(List.of(), columns);
    }

    /**
     * @param rows    the rows
     * @param columns each column's name, with {@code :<JDBC type>} when it is not {@code VARCHAR}
     * @return a result held whole
     */
    private static ResultSet held(final List<List<Object>> rows, final String... columns) {
        final ArrayNode described = Json.MAPPER.createArrayNode();
        for (final String column : columns) {
            final int colon = column.indexOf(':');
            final String type = colon < 0 ? VARCHAR : column.substring(colon + 1);
            described.addObject().put("name", colon < 0 ? column : column.substring(0, colon)).put("type", type)
                    .put("typeName", type.toLowerCase(java.util.Locale.ROOT)).put("nullable", true);
        }
        return DdcResultSet.held(described, rows);
    }

    @Override
    public <T> T unwrap(final Class<T> type) throws SQLException {
        if (type.isInstance(this)) {
            return type.cast(this);
        }
        throw Unsupported.feature("DatabaseMetaData.unwrap(" + type.getName() + ")");
    }

    @Override
    public boolean isWrapperFor(final Class<?> type) {
        return type.isInstance(this);
    }
}

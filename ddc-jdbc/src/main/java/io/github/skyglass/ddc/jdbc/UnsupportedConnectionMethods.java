package io.github.skyglass.ddc.jdbc;

/**
 * Every abstract method of {@code java.sql.Connection} that the driver does not offer, refused with
 * {@link Unsupported#feature}; generated from the JDK's interface, so no method stays undecided (ADR-153).
 */
interface UnsupportedConnectionMethods extends java.sql.Connection {
    @Override
    default void abort(final java.util.concurrent.Executor p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.abort");
    }

    @Override
    default void clearWarnings() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.clearWarnings");
    }

    @Override
    default void close() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.close");
    }

    @Override
    default void commit() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.commit");
    }

    @Override
    default java.sql.Array createArrayOf(final java.lang.String p0, final java.lang.Object[] p1) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.createArrayOf");
    }

    @Override
    default java.sql.Blob createBlob() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.createBlob");
    }

    @Override
    default java.sql.Clob createClob() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.createClob");
    }

    @Override
    default java.sql.NClob createNClob() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.createNClob");
    }

    @Override
    default java.sql.SQLXML createSQLXML() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.createSQLXML");
    }

    @Override
    default java.sql.Statement createStatement() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.createStatement");
    }

    @Override
    default java.sql.Statement createStatement(final int p0, final int p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.createStatement");
    }

    @Override
    default java.sql.Statement createStatement(final int p0, final int p1) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.createStatement");
    }

    @Override
    default java.sql.Struct createStruct(final java.lang.String p0, final java.lang.Object[] p1) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.createStruct");
    }

    @Override
    default boolean getAutoCommit() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.getAutoCommit");
    }

    @Override
    default java.lang.String getCatalog() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.getCatalog");
    }

    @Override
    default java.util.Properties getClientInfo() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.getClientInfo");
    }

    @Override
    default java.lang.String getClientInfo(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.getClientInfo");
    }

    @Override
    default int getHoldability() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.getHoldability");
    }

    @Override
    default java.sql.DatabaseMetaData getMetaData() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.getMetaData");
    }

    @Override
    default int getNetworkTimeout() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.getNetworkTimeout");
    }

    @Override
    default java.lang.String getSchema() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.getSchema");
    }

    @Override
    default int getTransactionIsolation() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.getTransactionIsolation");
    }

    @Override
    default java.util.Map<java.lang.String, java.lang.Class<?>> getTypeMap() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.getTypeMap");
    }

    @Override
    default java.sql.SQLWarning getWarnings() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.getWarnings");
    }

    @Override
    default boolean isClosed() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.isClosed");
    }

    @Override
    default boolean isReadOnly() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.isReadOnly");
    }

    @Override
    default boolean isValid(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.isValid");
    }

    @Override
    default boolean isWrapperFor(final java.lang.Class<?> p0) throws java.sql.SQLException {
        throw Unsupported.feature("Wrapper.isWrapperFor");
    }

    @Override
    default java.lang.String nativeSQL(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.nativeSQL");
    }

    @Override
    default java.sql.CallableStatement prepareCall(final java.lang.String p0, final int p1, final int p2, final int p3) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.prepareCall");
    }

    @Override
    default java.sql.CallableStatement prepareCall(final java.lang.String p0, final int p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.prepareCall");
    }

    @Override
    default java.sql.CallableStatement prepareCall(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.prepareCall");
    }

    @Override
    default java.sql.PreparedStatement prepareStatement(final java.lang.String p0, final int[] p1) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.prepareStatement");
    }

    @Override
    default java.sql.PreparedStatement prepareStatement(final java.lang.String p0, final java.lang.String[] p1) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.prepareStatement");
    }

    @Override
    default java.sql.PreparedStatement prepareStatement(final java.lang.String p0, final int p1, final int p2, final int p3) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.prepareStatement");
    }

    @Override
    default java.sql.PreparedStatement prepareStatement(final java.lang.String p0, final int p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.prepareStatement");
    }

    @Override
    default java.sql.PreparedStatement prepareStatement(final java.lang.String p0, final int p1) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.prepareStatement");
    }

    @Override
    default java.sql.PreparedStatement prepareStatement(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.prepareStatement");
    }

    @Override
    default void releaseSavepoint(final java.sql.Savepoint p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.releaseSavepoint");
    }

    @Override
    default void rollback() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.rollback");
    }

    @Override
    default void rollback(final java.sql.Savepoint p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.rollback");
    }

    @Override
    default void setAutoCommit(final boolean p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.setAutoCommit");
    }

    @Override
    default void setCatalog(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.setCatalog");
    }

    @Override
    default void setClientInfo(final java.lang.String p0, final java.lang.String p1) throws java.sql.SQLClientInfoException {
        throw new java.sql.SQLClientInfoException(Unsupported.feature("Connection.setClientInfo").getMessage(), "0A000", 0, java.util.Map.of());
    }

    @Override
    default void setClientInfo(final java.util.Properties p0) throws java.sql.SQLClientInfoException {
        throw new java.sql.SQLClientInfoException(Unsupported.feature("Connection.setClientInfo").getMessage(), "0A000", 0, java.util.Map.of());
    }

    @Override
    default void setHoldability(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.setHoldability");
    }

    @Override
    default void setNetworkTimeout(final java.util.concurrent.Executor p0, final int p1) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.setNetworkTimeout");
    }

    @Override
    default void setReadOnly(final boolean p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.setReadOnly");
    }

    @Override
    default java.sql.Savepoint setSavepoint() throws java.sql.SQLException {
        throw Unsupported.feature("Connection.setSavepoint");
    }

    @Override
    default java.sql.Savepoint setSavepoint(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.setSavepoint");
    }

    @Override
    default void setSchema(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.setSchema");
    }

    @Override
    default void setTransactionIsolation(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.setTransactionIsolation");
    }

    @Override
    default void setTypeMap(final java.util.Map<java.lang.String, java.lang.Class<?>> p0) throws java.sql.SQLException {
        throw Unsupported.feature("Connection.setTypeMap");
    }

    @Override
    default <T> T unwrap(final java.lang.Class<T> p0) throws java.sql.SQLException {
        throw Unsupported.feature("Wrapper.unwrap");
    }
}

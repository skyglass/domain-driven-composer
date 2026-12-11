package io.github.skyglass.ddc.jdbc;

/**
 * Every abstract method of {@code java.sql.Statement} that the driver does not offer, refused with
 * {@link Unsupported#feature}; generated from the JDK's interface, so no method stays undecided (ADR-153).
 */
interface UnsupportedStatementMethods extends java.sql.Statement {
    @Override
    default void addBatch(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.addBatch");
    }

    @Override
    default void cancel() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.cancel");
    }

    @Override
    default void clearBatch() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.clearBatch");
    }

    @Override
    default void clearWarnings() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.clearWarnings");
    }

    @Override
    default void close() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.close");
    }

    @Override
    default void closeOnCompletion() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.closeOnCompletion");
    }

    @Override
    default boolean execute(final java.lang.String p0, final int[] p1) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.execute");
    }

    @Override
    default boolean execute(final java.lang.String p0, final java.lang.String[] p1) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.execute");
    }

    @Override
    default boolean execute(final java.lang.String p0, final int p1) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.execute");
    }

    @Override
    default boolean execute(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.execute");
    }

    @Override
    default int[] executeBatch() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.executeBatch");
    }

    @Override
    default java.sql.ResultSet executeQuery(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.executeQuery");
    }

    @Override
    default int executeUpdate(final java.lang.String p0, final int[] p1) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.executeUpdate");
    }

    @Override
    default int executeUpdate(final java.lang.String p0, final java.lang.String[] p1) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.executeUpdate");
    }

    @Override
    default int executeUpdate(final java.lang.String p0, final int p1) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.executeUpdate");
    }

    @Override
    default int executeUpdate(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.executeUpdate");
    }

    @Override
    default java.sql.Connection getConnection() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getConnection");
    }

    @Override
    default int getFetchDirection() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getFetchDirection");
    }

    @Override
    default int getFetchSize() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getFetchSize");
    }

    @Override
    default java.sql.ResultSet getGeneratedKeys() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getGeneratedKeys");
    }

    @Override
    default int getMaxFieldSize() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getMaxFieldSize");
    }

    @Override
    default int getMaxRows() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getMaxRows");
    }

    @Override
    default boolean getMoreResults() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getMoreResults");
    }

    @Override
    default boolean getMoreResults(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getMoreResults");
    }

    @Override
    default int getQueryTimeout() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getQueryTimeout");
    }

    @Override
    default java.sql.ResultSet getResultSet() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getResultSet");
    }

    @Override
    default int getResultSetConcurrency() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getResultSetConcurrency");
    }

    @Override
    default int getResultSetHoldability() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getResultSetHoldability");
    }

    @Override
    default int getResultSetType() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getResultSetType");
    }

    @Override
    default int getUpdateCount() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getUpdateCount");
    }

    @Override
    default java.sql.SQLWarning getWarnings() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.getWarnings");
    }

    @Override
    default boolean isCloseOnCompletion() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.isCloseOnCompletion");
    }

    @Override
    default boolean isClosed() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.isClosed");
    }

    @Override
    default boolean isPoolable() throws java.sql.SQLException {
        throw Unsupported.feature("Statement.isPoolable");
    }

    @Override
    default boolean isWrapperFor(final java.lang.Class<?> p0) throws java.sql.SQLException {
        throw Unsupported.feature("Wrapper.isWrapperFor");
    }

    @Override
    default void setCursorName(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.setCursorName");
    }

    @Override
    default void setEscapeProcessing(final boolean p0) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.setEscapeProcessing");
    }

    @Override
    default void setFetchDirection(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.setFetchDirection");
    }

    @Override
    default void setFetchSize(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.setFetchSize");
    }

    @Override
    default void setMaxFieldSize(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.setMaxFieldSize");
    }

    @Override
    default void setMaxRows(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.setMaxRows");
    }

    @Override
    default void setPoolable(final boolean p0) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.setPoolable");
    }

    @Override
    default void setQueryTimeout(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("Statement.setQueryTimeout");
    }

    @Override
    default <T> T unwrap(final java.lang.Class<T> p0) throws java.sql.SQLException {
        throw Unsupported.feature("Wrapper.unwrap");
    }
}

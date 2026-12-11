package io.github.skyglass.ddc.jdbc;

/**
 * Every abstract method of {@code java.sql.ResultSetMetaData} that the driver does not offer, refused with
 * {@link Unsupported#feature}; generated from the JDK's interface, so no method stays undecided (ADR-153).
 */
interface UnsupportedResultSetMetaDataMethods extends java.sql.ResultSetMetaData {
    @Override
    default java.lang.String getCatalogName(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.getCatalogName");
    }

    @Override
    default java.lang.String getColumnClassName(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.getColumnClassName");
    }

    @Override
    default int getColumnCount() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.getColumnCount");
    }

    @Override
    default int getColumnDisplaySize(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.getColumnDisplaySize");
    }

    @Override
    default java.lang.String getColumnLabel(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.getColumnLabel");
    }

    @Override
    default java.lang.String getColumnName(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.getColumnName");
    }

    @Override
    default int getColumnType(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.getColumnType");
    }

    @Override
    default java.lang.String getColumnTypeName(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.getColumnTypeName");
    }

    @Override
    default int getPrecision(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.getPrecision");
    }

    @Override
    default int getScale(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.getScale");
    }

    @Override
    default java.lang.String getSchemaName(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.getSchemaName");
    }

    @Override
    default java.lang.String getTableName(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.getTableName");
    }

    @Override
    default boolean isAutoIncrement(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.isAutoIncrement");
    }

    @Override
    default boolean isCaseSensitive(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.isCaseSensitive");
    }

    @Override
    default boolean isCurrency(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.isCurrency");
    }

    @Override
    default boolean isDefinitelyWritable(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.isDefinitelyWritable");
    }

    @Override
    default int isNullable(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.isNullable");
    }

    @Override
    default boolean isReadOnly(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.isReadOnly");
    }

    @Override
    default boolean isSearchable(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.isSearchable");
    }

    @Override
    default boolean isSigned(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.isSigned");
    }

    @Override
    default boolean isWrapperFor(final java.lang.Class<?> p0) throws java.sql.SQLException {
        throw Unsupported.feature("Wrapper.isWrapperFor");
    }

    @Override
    default boolean isWritable(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSetMetaData.isWritable");
    }

    @Override
    default <T> T unwrap(final java.lang.Class<T> p0) throws java.sql.SQLException {
        throw Unsupported.feature("Wrapper.unwrap");
    }
}

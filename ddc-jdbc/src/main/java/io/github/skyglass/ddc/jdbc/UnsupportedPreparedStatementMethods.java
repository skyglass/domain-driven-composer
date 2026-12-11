package io.github.skyglass.ddc.jdbc;

/**
 * Every abstract method of {@code java.sql.PreparedStatement} that the driver does not offer, refused with
 * {@link Unsupported#feature}; generated from the JDK's interface, so no method stays undecided (ADR-153).
 */
interface UnsupportedPreparedStatementMethods extends UnsupportedStatementMethods, java.sql.PreparedStatement {
    @Override
    default void addBatch() throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.addBatch");
    }

    @Override
    default void clearParameters() throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.clearParameters");
    }

    @Override
    default boolean execute() throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.execute");
    }

    @Override
    default java.sql.ResultSet executeQuery() throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.executeQuery");
    }

    @Override
    default int executeUpdate() throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.executeUpdate");
    }

    @Override
    default java.sql.ResultSetMetaData getMetaData() throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.getMetaData");
    }

    @Override
    default java.sql.ParameterMetaData getParameterMetaData() throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.getParameterMetaData");
    }

    @Override
    default void setArray(final int p0, final java.sql.Array p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setArray");
    }

    @Override
    default void setAsciiStream(final int p0, final java.io.InputStream p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setAsciiStream");
    }

    @Override
    default void setAsciiStream(final int p0, final java.io.InputStream p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setAsciiStream");
    }

    @Override
    default void setAsciiStream(final int p0, final java.io.InputStream p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setAsciiStream");
    }

    @Override
    default void setBigDecimal(final int p0, final java.math.BigDecimal p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setBigDecimal");
    }

    @Override
    default void setBinaryStream(final int p0, final java.io.InputStream p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setBinaryStream");
    }

    @Override
    default void setBinaryStream(final int p0, final java.io.InputStream p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setBinaryStream");
    }

    @Override
    default void setBinaryStream(final int p0, final java.io.InputStream p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setBinaryStream");
    }

    @Override
    default void setBlob(final int p0, final java.io.InputStream p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setBlob");
    }

    @Override
    default void setBlob(final int p0, final java.io.InputStream p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setBlob");
    }

    @Override
    default void setBlob(final int p0, final java.sql.Blob p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setBlob");
    }

    @Override
    default void setBoolean(final int p0, final boolean p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setBoolean");
    }

    @Override
    default void setByte(final int p0, final byte p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setByte");
    }

    @Override
    default void setBytes(final int p0, final byte[] p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setBytes");
    }

    @Override
    default void setCharacterStream(final int p0, final java.io.Reader p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setCharacterStream");
    }

    @Override
    default void setCharacterStream(final int p0, final java.io.Reader p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setCharacterStream");
    }

    @Override
    default void setCharacterStream(final int p0, final java.io.Reader p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setCharacterStream");
    }

    @Override
    default void setClob(final int p0, final java.io.Reader p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setClob");
    }

    @Override
    default void setClob(final int p0, final java.io.Reader p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setClob");
    }

    @Override
    default void setClob(final int p0, final java.sql.Clob p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setClob");
    }

    @Override
    default void setDate(final int p0, final java.sql.Date p1, final java.util.Calendar p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setDate");
    }

    @Override
    default void setDate(final int p0, final java.sql.Date p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setDate");
    }

    @Override
    default void setDouble(final int p0, final double p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setDouble");
    }

    @Override
    default void setFloat(final int p0, final float p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setFloat");
    }

    @Override
    default void setInt(final int p0, final int p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setInt");
    }

    @Override
    default void setLong(final int p0, final long p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setLong");
    }

    @Override
    default void setNCharacterStream(final int p0, final java.io.Reader p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setNCharacterStream");
    }

    @Override
    default void setNCharacterStream(final int p0, final java.io.Reader p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setNCharacterStream");
    }

    @Override
    default void setNClob(final int p0, final java.io.Reader p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setNClob");
    }

    @Override
    default void setNClob(final int p0, final java.io.Reader p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setNClob");
    }

    @Override
    default void setNClob(final int p0, final java.sql.NClob p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setNClob");
    }

    @Override
    default void setNString(final int p0, final java.lang.String p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setNString");
    }

    @Override
    default void setNull(final int p0, final int p1, final java.lang.String p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setNull");
    }

    @Override
    default void setNull(final int p0, final int p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setNull");
    }

    @Override
    default void setObject(final int p0, final java.lang.Object p1, final int p2, final int p3) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setObject");
    }

    @Override
    default void setObject(final int p0, final java.lang.Object p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setObject");
    }

    @Override
    default void setObject(final int p0, final java.lang.Object p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setObject");
    }

    @Override
    default void setRef(final int p0, final java.sql.Ref p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setRef");
    }

    @Override
    default void setRowId(final int p0, final java.sql.RowId p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setRowId");
    }

    @Override
    default void setSQLXML(final int p0, final java.sql.SQLXML p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setSQLXML");
    }

    @Override
    default void setShort(final int p0, final short p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setShort");
    }

    @Override
    default void setString(final int p0, final java.lang.String p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setString");
    }

    @Override
    default void setTime(final int p0, final java.sql.Time p1, final java.util.Calendar p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setTime");
    }

    @Override
    default void setTime(final int p0, final java.sql.Time p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setTime");
    }

    @Override
    default void setTimestamp(final int p0, final java.sql.Timestamp p1, final java.util.Calendar p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setTimestamp");
    }

    @Override
    default void setTimestamp(final int p0, final java.sql.Timestamp p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setTimestamp");
    }

    @Override
    default void setURL(final int p0, final java.net.URL p1) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setURL");
    }

    /** @deprecated since JDBC 2.0, as in {@code java.sql.PreparedStatement} */
    @Deprecated(since = "1.2")
    @Override
    default void setUnicodeStream(final int p0, final java.io.InputStream p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("PreparedStatement.setUnicodeStream");
    }
}

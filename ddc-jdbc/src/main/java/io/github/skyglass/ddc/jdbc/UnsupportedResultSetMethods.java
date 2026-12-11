package io.github.skyglass.ddc.jdbc;

/**
 * Every abstract method of {@code java.sql.ResultSet} that the driver does not offer, refused with
 * {@link Unsupported#feature}; generated from the JDK's interface, so no method stays undecided (ADR-153).
 */
interface UnsupportedResultSetMethods extends java.sql.ResultSet {
    @Override
    default boolean absolute(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.absolute");
    }

    @Override
    default void afterLast() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.afterLast");
    }

    @Override
    default void beforeFirst() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.beforeFirst");
    }

    @Override
    default void cancelRowUpdates() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.cancelRowUpdates");
    }

    @Override
    default void clearWarnings() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.clearWarnings");
    }

    @Override
    default void close() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.close");
    }

    @Override
    default void deleteRow() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.deleteRow");
    }

    @Override
    default int findColumn(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.findColumn");
    }

    @Override
    default boolean first() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.first");
    }

    @Override
    default java.sql.Array getArray(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getArray");
    }

    @Override
    default java.sql.Array getArray(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getArray");
    }

    @Override
    default java.io.InputStream getAsciiStream(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getAsciiStream");
    }

    @Override
    default java.io.InputStream getAsciiStream(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getAsciiStream");
    }

    /** @deprecated since JDBC 2.0, as in {@code java.sql.ResultSet} */
    @Deprecated(since = "1.2")
    @Override
    default java.math.BigDecimal getBigDecimal(final java.lang.String p0, final int p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getBigDecimal");
    }

    @Override
    default java.math.BigDecimal getBigDecimal(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getBigDecimal");
    }

    /** @deprecated since JDBC 2.0, as in {@code java.sql.ResultSet} */
    @Deprecated(since = "1.2")
    @Override
    default java.math.BigDecimal getBigDecimal(final int p0, final int p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getBigDecimal");
    }

    @Override
    default java.math.BigDecimal getBigDecimal(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getBigDecimal");
    }

    @Override
    default java.io.InputStream getBinaryStream(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getBinaryStream");
    }

    @Override
    default java.io.InputStream getBinaryStream(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getBinaryStream");
    }

    @Override
    default java.sql.Blob getBlob(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getBlob");
    }

    @Override
    default java.sql.Blob getBlob(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getBlob");
    }

    @Override
    default boolean getBoolean(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getBoolean");
    }

    @Override
    default boolean getBoolean(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getBoolean");
    }

    @Override
    default byte getByte(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getByte");
    }

    @Override
    default byte getByte(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getByte");
    }

    @Override
    default byte[] getBytes(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getBytes");
    }

    @Override
    default byte[] getBytes(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getBytes");
    }

    @Override
    default java.io.Reader getCharacterStream(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getCharacterStream");
    }

    @Override
    default java.io.Reader getCharacterStream(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getCharacterStream");
    }

    @Override
    default java.sql.Clob getClob(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getClob");
    }

    @Override
    default java.sql.Clob getClob(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getClob");
    }

    @Override
    default int getConcurrency() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getConcurrency");
    }

    @Override
    default java.lang.String getCursorName() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getCursorName");
    }

    @Override
    default java.sql.Date getDate(final java.lang.String p0, final java.util.Calendar p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getDate");
    }

    @Override
    default java.sql.Date getDate(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getDate");
    }

    @Override
    default java.sql.Date getDate(final int p0, final java.util.Calendar p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getDate");
    }

    @Override
    default java.sql.Date getDate(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getDate");
    }

    @Override
    default double getDouble(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getDouble");
    }

    @Override
    default double getDouble(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getDouble");
    }

    @Override
    default int getFetchDirection() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getFetchDirection");
    }

    @Override
    default int getFetchSize() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getFetchSize");
    }

    @Override
    default float getFloat(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getFloat");
    }

    @Override
    default float getFloat(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getFloat");
    }

    @Override
    default int getHoldability() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getHoldability");
    }

    @Override
    default int getInt(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getInt");
    }

    @Override
    default int getInt(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getInt");
    }

    @Override
    default long getLong(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getLong");
    }

    @Override
    default long getLong(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getLong");
    }

    @Override
    default java.sql.ResultSetMetaData getMetaData() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getMetaData");
    }

    @Override
    default java.io.Reader getNCharacterStream(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getNCharacterStream");
    }

    @Override
    default java.io.Reader getNCharacterStream(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getNCharacterStream");
    }

    @Override
    default java.sql.NClob getNClob(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getNClob");
    }

    @Override
    default java.sql.NClob getNClob(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getNClob");
    }

    @Override
    default java.lang.String getNString(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getNString");
    }

    @Override
    default java.lang.String getNString(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getNString");
    }

    @Override
    default <T> T getObject(final java.lang.String p0, final java.lang.Class<T> p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getObject");
    }

    @Override
    default java.lang.Object getObject(final java.lang.String p0, final java.util.Map<java.lang.String, java.lang.Class<?>> p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getObject");
    }

    @Override
    default java.lang.Object getObject(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getObject");
    }

    @Override
    default <T> T getObject(final int p0, final java.lang.Class<T> p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getObject");
    }

    @Override
    default java.lang.Object getObject(final int p0, final java.util.Map<java.lang.String, java.lang.Class<?>> p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getObject");
    }

    @Override
    default java.lang.Object getObject(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getObject");
    }

    @Override
    default java.sql.Ref getRef(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getRef");
    }

    @Override
    default java.sql.Ref getRef(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getRef");
    }

    @Override
    default int getRow() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getRow");
    }

    @Override
    default java.sql.RowId getRowId(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getRowId");
    }

    @Override
    default java.sql.RowId getRowId(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getRowId");
    }

    @Override
    default java.sql.SQLXML getSQLXML(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getSQLXML");
    }

    @Override
    default java.sql.SQLXML getSQLXML(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getSQLXML");
    }

    @Override
    default short getShort(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getShort");
    }

    @Override
    default short getShort(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getShort");
    }

    @Override
    default java.sql.Statement getStatement() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getStatement");
    }

    @Override
    default java.lang.String getString(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getString");
    }

    @Override
    default java.lang.String getString(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getString");
    }

    @Override
    default java.sql.Time getTime(final java.lang.String p0, final java.util.Calendar p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getTime");
    }

    @Override
    default java.sql.Time getTime(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getTime");
    }

    @Override
    default java.sql.Time getTime(final int p0, final java.util.Calendar p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getTime");
    }

    @Override
    default java.sql.Time getTime(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getTime");
    }

    @Override
    default java.sql.Timestamp getTimestamp(final java.lang.String p0, final java.util.Calendar p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getTimestamp");
    }

    @Override
    default java.sql.Timestamp getTimestamp(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getTimestamp");
    }

    @Override
    default java.sql.Timestamp getTimestamp(final int p0, final java.util.Calendar p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getTimestamp");
    }

    @Override
    default java.sql.Timestamp getTimestamp(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getTimestamp");
    }

    @Override
    default int getType() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getType");
    }

    @Override
    default java.net.URL getURL(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getURL");
    }

    @Override
    default java.net.URL getURL(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getURL");
    }

    /** @deprecated since JDBC 2.0, as in {@code java.sql.ResultSet} */
    @Deprecated(since = "1.2")
    @Override
    default java.io.InputStream getUnicodeStream(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getUnicodeStream");
    }

    /** @deprecated since JDBC 2.0, as in {@code java.sql.ResultSet} */
    @Deprecated(since = "1.2")
    @Override
    default java.io.InputStream getUnicodeStream(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getUnicodeStream");
    }

    @Override
    default java.sql.SQLWarning getWarnings() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.getWarnings");
    }

    @Override
    default void insertRow() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.insertRow");
    }

    @Override
    default boolean isAfterLast() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.isAfterLast");
    }

    @Override
    default boolean isBeforeFirst() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.isBeforeFirst");
    }

    @Override
    default boolean isClosed() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.isClosed");
    }

    @Override
    default boolean isFirst() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.isFirst");
    }

    @Override
    default boolean isLast() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.isLast");
    }

    @Override
    default boolean isWrapperFor(final java.lang.Class<?> p0) throws java.sql.SQLException {
        throw Unsupported.feature("Wrapper.isWrapperFor");
    }

    @Override
    default boolean last() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.last");
    }

    @Override
    default void moveToCurrentRow() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.moveToCurrentRow");
    }

    @Override
    default void moveToInsertRow() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.moveToInsertRow");
    }

    @Override
    default boolean next() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.next");
    }

    @Override
    default boolean previous() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.previous");
    }

    @Override
    default void refreshRow() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.refreshRow");
    }

    @Override
    default boolean relative(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.relative");
    }

    @Override
    default boolean rowDeleted() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.rowDeleted");
    }

    @Override
    default boolean rowInserted() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.rowInserted");
    }

    @Override
    default boolean rowUpdated() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.rowUpdated");
    }

    @Override
    default void setFetchDirection(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.setFetchDirection");
    }

    @Override
    default void setFetchSize(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.setFetchSize");
    }

    @Override
    default <T> T unwrap(final java.lang.Class<T> p0) throws java.sql.SQLException {
        throw Unsupported.feature("Wrapper.unwrap");
    }

    @Override
    default void updateArray(final java.lang.String p0, final java.sql.Array p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateArray");
    }

    @Override
    default void updateArray(final int p0, final java.sql.Array p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateArray");
    }

    @Override
    default void updateAsciiStream(final java.lang.String p0, final java.io.InputStream p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateAsciiStream");
    }

    @Override
    default void updateAsciiStream(final java.lang.String p0, final java.io.InputStream p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateAsciiStream");
    }

    @Override
    default void updateAsciiStream(final java.lang.String p0, final java.io.InputStream p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateAsciiStream");
    }

    @Override
    default void updateAsciiStream(final int p0, final java.io.InputStream p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateAsciiStream");
    }

    @Override
    default void updateAsciiStream(final int p0, final java.io.InputStream p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateAsciiStream");
    }

    @Override
    default void updateAsciiStream(final int p0, final java.io.InputStream p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateAsciiStream");
    }

    @Override
    default void updateBigDecimal(final java.lang.String p0, final java.math.BigDecimal p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBigDecimal");
    }

    @Override
    default void updateBigDecimal(final int p0, final java.math.BigDecimal p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBigDecimal");
    }

    @Override
    default void updateBinaryStream(final java.lang.String p0, final java.io.InputStream p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBinaryStream");
    }

    @Override
    default void updateBinaryStream(final java.lang.String p0, final java.io.InputStream p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBinaryStream");
    }

    @Override
    default void updateBinaryStream(final java.lang.String p0, final java.io.InputStream p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBinaryStream");
    }

    @Override
    default void updateBinaryStream(final int p0, final java.io.InputStream p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBinaryStream");
    }

    @Override
    default void updateBinaryStream(final int p0, final java.io.InputStream p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBinaryStream");
    }

    @Override
    default void updateBinaryStream(final int p0, final java.io.InputStream p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBinaryStream");
    }

    @Override
    default void updateBlob(final java.lang.String p0, final java.io.InputStream p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBlob");
    }

    @Override
    default void updateBlob(final java.lang.String p0, final java.io.InputStream p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBlob");
    }

    @Override
    default void updateBlob(final java.lang.String p0, final java.sql.Blob p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBlob");
    }

    @Override
    default void updateBlob(final int p0, final java.io.InputStream p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBlob");
    }

    @Override
    default void updateBlob(final int p0, final java.io.InputStream p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBlob");
    }

    @Override
    default void updateBlob(final int p0, final java.sql.Blob p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBlob");
    }

    @Override
    default void updateBoolean(final java.lang.String p0, final boolean p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBoolean");
    }

    @Override
    default void updateBoolean(final int p0, final boolean p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBoolean");
    }

    @Override
    default void updateByte(final java.lang.String p0, final byte p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateByte");
    }

    @Override
    default void updateByte(final int p0, final byte p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateByte");
    }

    @Override
    default void updateBytes(final java.lang.String p0, final byte[] p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBytes");
    }

    @Override
    default void updateBytes(final int p0, final byte[] p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateBytes");
    }

    @Override
    default void updateCharacterStream(final java.lang.String p0, final java.io.Reader p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateCharacterStream");
    }

    @Override
    default void updateCharacterStream(final java.lang.String p0, final java.io.Reader p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateCharacterStream");
    }

    @Override
    default void updateCharacterStream(final java.lang.String p0, final java.io.Reader p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateCharacterStream");
    }

    @Override
    default void updateCharacterStream(final int p0, final java.io.Reader p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateCharacterStream");
    }

    @Override
    default void updateCharacterStream(final int p0, final java.io.Reader p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateCharacterStream");
    }

    @Override
    default void updateCharacterStream(final int p0, final java.io.Reader p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateCharacterStream");
    }

    @Override
    default void updateClob(final java.lang.String p0, final java.io.Reader p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateClob");
    }

    @Override
    default void updateClob(final java.lang.String p0, final java.io.Reader p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateClob");
    }

    @Override
    default void updateClob(final java.lang.String p0, final java.sql.Clob p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateClob");
    }

    @Override
    default void updateClob(final int p0, final java.io.Reader p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateClob");
    }

    @Override
    default void updateClob(final int p0, final java.io.Reader p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateClob");
    }

    @Override
    default void updateClob(final int p0, final java.sql.Clob p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateClob");
    }

    @Override
    default void updateDate(final java.lang.String p0, final java.sql.Date p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateDate");
    }

    @Override
    default void updateDate(final int p0, final java.sql.Date p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateDate");
    }

    @Override
    default void updateDouble(final java.lang.String p0, final double p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateDouble");
    }

    @Override
    default void updateDouble(final int p0, final double p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateDouble");
    }

    @Override
    default void updateFloat(final java.lang.String p0, final float p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateFloat");
    }

    @Override
    default void updateFloat(final int p0, final float p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateFloat");
    }

    @Override
    default void updateInt(final java.lang.String p0, final int p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateInt");
    }

    @Override
    default void updateInt(final int p0, final int p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateInt");
    }

    @Override
    default void updateLong(final java.lang.String p0, final long p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateLong");
    }

    @Override
    default void updateLong(final int p0, final long p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateLong");
    }

    @Override
    default void updateNCharacterStream(final java.lang.String p0, final java.io.Reader p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateNCharacterStream");
    }

    @Override
    default void updateNCharacterStream(final java.lang.String p0, final java.io.Reader p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateNCharacterStream");
    }

    @Override
    default void updateNCharacterStream(final int p0, final java.io.Reader p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateNCharacterStream");
    }

    @Override
    default void updateNCharacterStream(final int p0, final java.io.Reader p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateNCharacterStream");
    }

    @Override
    default void updateNClob(final java.lang.String p0, final java.io.Reader p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateNClob");
    }

    @Override
    default void updateNClob(final java.lang.String p0, final java.io.Reader p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateNClob");
    }

    @Override
    default void updateNClob(final java.lang.String p0, final java.sql.NClob p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateNClob");
    }

    @Override
    default void updateNClob(final int p0, final java.io.Reader p1, final long p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateNClob");
    }

    @Override
    default void updateNClob(final int p0, final java.io.Reader p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateNClob");
    }

    @Override
    default void updateNClob(final int p0, final java.sql.NClob p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateNClob");
    }

    @Override
    default void updateNString(final java.lang.String p0, final java.lang.String p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateNString");
    }

    @Override
    default void updateNString(final int p0, final java.lang.String p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateNString");
    }

    @Override
    default void updateNull(final java.lang.String p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateNull");
    }

    @Override
    default void updateNull(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateNull");
    }

    @Override
    default void updateObject(final java.lang.String p0, final java.lang.Object p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateObject");
    }

    @Override
    default void updateObject(final java.lang.String p0, final java.lang.Object p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateObject");
    }

    @Override
    default void updateObject(final int p0, final java.lang.Object p1, final int p2) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateObject");
    }

    @Override
    default void updateObject(final int p0, final java.lang.Object p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateObject");
    }

    @Override
    default void updateRef(final java.lang.String p0, final java.sql.Ref p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateRef");
    }

    @Override
    default void updateRef(final int p0, final java.sql.Ref p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateRef");
    }

    @Override
    default void updateRow() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateRow");
    }

    @Override
    default void updateRowId(final java.lang.String p0, final java.sql.RowId p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateRowId");
    }

    @Override
    default void updateRowId(final int p0, final java.sql.RowId p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateRowId");
    }

    @Override
    default void updateSQLXML(final java.lang.String p0, final java.sql.SQLXML p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateSQLXML");
    }

    @Override
    default void updateSQLXML(final int p0, final java.sql.SQLXML p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateSQLXML");
    }

    @Override
    default void updateShort(final java.lang.String p0, final short p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateShort");
    }

    @Override
    default void updateShort(final int p0, final short p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateShort");
    }

    @Override
    default void updateString(final java.lang.String p0, final java.lang.String p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateString");
    }

    @Override
    default void updateString(final int p0, final java.lang.String p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateString");
    }

    @Override
    default void updateTime(final java.lang.String p0, final java.sql.Time p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateTime");
    }

    @Override
    default void updateTime(final int p0, final java.sql.Time p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateTime");
    }

    @Override
    default void updateTimestamp(final java.lang.String p0, final java.sql.Timestamp p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateTimestamp");
    }

    @Override
    default void updateTimestamp(final int p0, final java.sql.Timestamp p1) throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.updateTimestamp");
    }

    @Override
    default boolean wasNull() throws java.sql.SQLException {
        throw Unsupported.feature("ResultSet.wasNull");
    }
}

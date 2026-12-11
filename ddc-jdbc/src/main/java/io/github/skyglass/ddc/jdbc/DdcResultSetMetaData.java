package io.github.skyglass.ddc.jdbc;

import java.sql.SQLException;
import java.util.List;

import io.github.skyglass.ddc.errors.ErrorMessage;

/** The columns of a result, as the database describes them through the gateway. */
final class DdcResultSetMetaData implements UnsupportedResultSetMetaDataMethods {
    private final List<Column> columns;

    DdcResultSetMetaData(final List<Column> columns) {
        this.columns = List.copyOf(columns);
    }

    private Column column(final int column) throws SQLException {
        if (column < 1 || column > this.columns.size()) {
            throw new SQLException(ErrorMessage.error("E-JDBC-16")
                    .message("The column index {{index}} is out of range; the result has {{count}} columns.", column,
                            this.columns.size())
                    .mitigation("Pass an index from 1 to {{count}}.", this.columns.size()).toString(), "22023");
        }
        return this.columns.get(column - 1);
    }

    @Override
    public int getColumnCount() {
        return this.columns.size();
    }

    @Override
    public String getColumnLabel(final int column) throws SQLException {
        return column(column).name();
    }

    @Override
    public String getColumnName(final int column) throws SQLException {
        return column(column).name();
    }

    @Override
    public int getColumnType(final int column) throws SQLException {
        return column(column).type().getVendorTypeNumber();
    }

    @Override
    public String getColumnTypeName(final int column) throws SQLException {
        return column(column).typeName();
    }

    @Override
    public String getColumnClassName(final int column) throws SQLException {
        return column(column).className();
    }

    @Override
    public int getPrecision(final int column) throws SQLException {
        return column(column).precision();
    }

    @Override
    public int getScale(final int column) throws SQLException {
        return column(column).scale();
    }

    @Override
    public int getColumnDisplaySize(final int column) throws SQLException {
        final Column described = column(column);
        return described.precision() > 0 ? described.precision() : Integer.MAX_VALUE;
    }

    @Override
    public int isNullable(final int column) throws SQLException {
        return column(column).nullable() ? columnNullable : columnNoNulls;
    }

    @Override
    public boolean isSigned(final int column) throws SQLException {
        return column(column).signed();
    }

    @Override
    public boolean isAutoIncrement(final int column) throws SQLException {
        column(column);
        return false;
    }

    @Override
    public boolean isCaseSensitive(final int column) throws SQLException {
        return !column(column).signed();
    }

    @Override
    public boolean isSearchable(final int column) throws SQLException {
        column(column);
        return true;
    }

    @Override
    public boolean isCurrency(final int column) throws SQLException {
        return "money".equalsIgnoreCase(column(column).typeName());
    }

    @Override
    public boolean isReadOnly(final int column) throws SQLException {
        column(column);
        return false;
    }

    @Override
    public boolean isWritable(final int column) throws SQLException {
        column(column);
        return true;
    }

    @Override
    public boolean isDefinitelyWritable(final int column) throws SQLException {
        column(column);
        return false;
    }

    @Override
    public String getSchemaName(final int column) throws SQLException {
        column(column);
        return "";
    }

    @Override
    public String getTableName(final int column) throws SQLException {
        column(column);
        return "";
    }

    @Override
    public String getCatalogName(final int column) throws SQLException {
        column(column);
        return "";
    }

    @Override
    public <T> T unwrap(final Class<T> type) throws SQLException {
        if (type.isInstance(this)) {
            return type.cast(this);
        }
        throw Unsupported.feature("ResultSetMetaData.unwrap(" + type.getName() + ")");
    }

    @Override
    public boolean isWrapperFor(final Class<?> type) {
        return type.isInstance(this);
    }
}

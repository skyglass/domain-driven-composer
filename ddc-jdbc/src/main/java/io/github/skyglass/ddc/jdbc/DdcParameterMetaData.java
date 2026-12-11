package io.github.skyglass.ddc.jdbc;

import java.sql.SQLException;

import io.github.skyglass.ddc.errors.ErrorMessage;

/** The parameters of a prepared statement: their number and mode; the gateway's protocol carries no types of them. */
final class DdcParameterMetaData implements UnsupportedParameterMetaDataMethods {
    private final int count;

    DdcParameterMetaData(final int count) {
        this.count = count;
    }

    private void check(final int parameter) throws SQLException {
        if (parameter < 1 || parameter > this.count) {
            throw new SQLException(ErrorMessage.error("E-JDBC-25")
                    .message("The parameter index {{index}} is out of range; the statement has {{count}}.", parameter,
                            this.count)
                    .mitigation("Pass an index from 1 to {{count}}.", this.count).toString(), "22023");
        }
    }

    @Override
    public int getParameterCount() {
        return this.count;
    }

    @Override
    public int getParameterMode(final int parameter) throws SQLException {
        check(parameter);
        return parameterModeIn;
    }

    @Override
    public int isNullable(final int parameter) throws SQLException {
        check(parameter);
        return parameterNullableUnknown;
    }

    @Override
    public <T> T unwrap(final Class<T> type) throws SQLException {
        if (type.isInstance(this)) {
            return type.cast(this);
        }
        throw Unsupported.feature("ParameterMetaData.unwrap(" + type.getName() + ")");
    }

    @Override
    public boolean isWrapperFor(final Class<?> type) {
        return type.isInstance(this);
    }
}

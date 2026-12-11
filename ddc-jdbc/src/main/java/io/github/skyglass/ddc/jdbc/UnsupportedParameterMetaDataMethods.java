package io.github.skyglass.ddc.jdbc;

/**
 * Every abstract method of {@code java.sql.ParameterMetaData} that the driver does not offer, refused with
 * {@link Unsupported#feature}; generated from the JDK's interface, so no method stays undecided (ADR-153).
 */
interface UnsupportedParameterMetaDataMethods extends java.sql.ParameterMetaData {
    @Override
    default java.lang.String getParameterClassName(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ParameterMetaData.getParameterClassName");
    }

    @Override
    default int getParameterCount() throws java.sql.SQLException {
        throw Unsupported.feature("ParameterMetaData.getParameterCount");
    }

    @Override
    default int getParameterMode(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ParameterMetaData.getParameterMode");
    }

    @Override
    default int getParameterType(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ParameterMetaData.getParameterType");
    }

    @Override
    default java.lang.String getParameterTypeName(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ParameterMetaData.getParameterTypeName");
    }

    @Override
    default int getPrecision(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ParameterMetaData.getPrecision");
    }

    @Override
    default int getScale(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ParameterMetaData.getScale");
    }

    @Override
    default int isNullable(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ParameterMetaData.isNullable");
    }

    @Override
    default boolean isSigned(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("ParameterMetaData.isSigned");
    }

    @Override
    default boolean isWrapperFor(final java.lang.Class<?> p0) throws java.sql.SQLException {
        throw Unsupported.feature("Wrapper.isWrapperFor");
    }

    @Override
    default <T> T unwrap(final java.lang.Class<T> p0) throws java.sql.SQLException {
        throw Unsupported.feature("Wrapper.unwrap");
    }
}

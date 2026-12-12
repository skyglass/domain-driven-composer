package io.github.skyglass.ddc.jdbc;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.JDBCType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;


/**
 * An array value of a result, as {@code getArray} and {@code getObject} return it: its elements in the Java type of its
 * element type, and its text as the database writes it.
 */
final class DdcArray implements Array {
    private static final String GET_RESULT_SET = "Array.getResultSet";
    private static final Map<String, JDBCType> ELEMENT_TYPES = Map.of("int2", JDBCType.SMALLINT, "int4",
            JDBCType.INTEGER, "int8", JDBCType.BIGINT, "numeric", JDBCType.NUMERIC, "float4", JDBCType.REAL, "float8",
            JDBCType.DOUBLE, "bool", JDBCType.BIT, "text", JDBCType.VARCHAR, "varchar", JDBCType.VARCHAR);
    private final String baseTypeName;
    private final JDBCType baseType;
    private final List<?> values;
    private final String text;

    /**
     * @param typeName the array column's type name, such as {@code _text}
     * @param values   the array's JSON value
     * @param text     the array's text
     */
    DdcArray(final String typeName, final List<?> values, final String text) {
        this.baseTypeName = typeName.startsWith("_") ? typeName.substring(1) : typeName;
        this.baseType = ELEMENT_TYPES.getOrDefault(this.baseTypeName.toLowerCase(Locale.ROOT), JDBCType.OTHER);
        this.values = values;
        this.text = text;
    }

    @Override
    public String getBaseTypeName() {
        return this.baseTypeName;
    }

    @Override
    public int getBaseType() {
        return this.baseType.getVendorTypeNumber();
    }

    @Override
    public Object getArray() {
        return elements(this.values, 0, this.values.size());
    }

    @Override
    public Object getArray(final Map<String, Class<?>> map) {
        return getArray();
    }

    @Override
    public Object getArray(final long index, final int count) throws SQLException {
        if (index < 1 || count < 0 || index - 1 + count > this.values.size()) {
            throw new SQLException(io.github.skyglass.ddc.errors.ErrorMessage.error("E-JDBC-28")
                    .message("The slice from {{index}} of {{count}} elements lies outside the array of {{size}}.",
                            index, count, this.values.size())
                    .mitigation("Ask for a slice from 1 to the array's length.").toString(), "2202E");
        }
        return elements(this.values, (int) index - 1, count);
    }

    @Override
    public Object getArray(final long index, final int count, final Map<String, Class<?>> map) throws SQLException {
        return getArray(index, count);
    }

    private Object[] elements(final List<?> array, final int from, final int count) {
        final Object[] elements = (Object[]) java.lang.reflect.Array.newInstance(elementClass(), count);
        for (int position = 0; position < count; position++) {
            final Object element = array.get(from + position);
            if (Column.absent(element)) {
                elements[position] = null;
            } else if (element instanceof List<?> nested) {
                elements[position] = elements(nested, 0, nested.size());
            } else {
                elements[position] = element(element);
            }
        }
        return elements;
    }

    private Class<?> elementClass() {
        return nested() ? Object.class : switch (this.baseType) {
        case SMALLINT, INTEGER -> Integer.class;
        case BIGINT -> Long.class;
        case NUMERIC -> BigDecimal.class;
        case REAL -> Float.class;
        case DOUBLE -> Double.class;
        case BIT -> Boolean.class;
        default -> String.class;
        };
    }

    private boolean nested() {
        for (final Object element : this.values) {
            if (element instanceof List) {
                return true;
            }
        }
        return false;
    }

    private Object element(final Object element) {
        return switch (this.baseType) {
        case SMALLINT, INTEGER -> Math.toIntExact(Values.asLong(element));
        case BIGINT -> Values.asLong(element);
        case NUMERIC -> element instanceof Number number ? Values.decimal(number) : new BigDecimal(Values.text(element));
        case REAL -> (float) Values.asDouble(element);
        case DOUBLE -> Values.asDouble(element);
        case BIT -> Values.asBoolean(element);
        default -> Values.text(element);
        };
    }

    @Override
    public ResultSet getResultSet() throws SQLException {
        throw Unsupported.feature(GET_RESULT_SET);
    }

    @Override
    public ResultSet getResultSet(final Map<String, Class<?>> map) throws SQLException {
        throw Unsupported.feature(GET_RESULT_SET);
    }

    @Override
    public ResultSet getResultSet(final long index, final int count) throws SQLException {
        throw Unsupported.feature(GET_RESULT_SET);
    }

    @Override
    public ResultSet getResultSet(final long index, final int count, final Map<String, Class<?>> map)
            throws SQLException {
        throw Unsupported.feature(GET_RESULT_SET);
    }

    @Override
    public void free() {
        // An array holds no resource of the gateway.
    }

    @Override
    public String toString() {
        return this.text;
    }
}

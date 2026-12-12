package io.github.skyglass.ddc.jdbc;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.Types;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DdcArrayTest {
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = { "_int2|[1,2]|" + Types.SMALLINT + "|1", "_int4|[1,2]|" + Types.INTEGER + "|1",
            "_int8|[1,2]|" + Types.BIGINT + "|1", "_numeric|[1.5,\"2\"]|" + Types.NUMERIC + "|1.5",
            "_float4|[1.5]|" + Types.REAL + "|1.5", "_float8|[1.5]|" + Types.DOUBLE + "|1.5",
            "_bool|[true]|" + Types.BIT + "|true", "_varchar|[\"a\"]|" + Types.VARCHAR + "|a",
            "_money|[\"$1.00\"]|" + Types.OTHER + "|$1.00" })
    void givesTheElementsInTheJavaTypeOfTheirElementType(final String typeName, final String json, final int type,
            final String first) {
        final DdcArray array = new DdcArray(typeName, (java.util.List<?>) Values.of(Json.MAPPER.readTree(json)), json);
        assertThat(array.getBaseType()).isEqualTo(type);
        final Object element = ((Object[]) array.getArray())[0];
        assertThat(element).hasToString(first);
        if (type == Types.NUMERIC) {
            assertThat(element).isInstanceOf(BigDecimal.class);
            assertThat(((Object[]) array.getArray())[1]).isEqualTo(new BigDecimal("2"));
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = { "int4|[[1,2],[3]]" })
    void keepsNestedArraysAsArrays(final String typeName, final String json) {
        final Object[] rows = (Object[]) new DdcArray(typeName, (java.util.List<?>) Values.of(Json.MAPPER.readTree(json)), json).getArray();
        assertThat((Object[]) rows[0]).containsExactly(1, 2);
        assertThat((Object[]) rows[1]).containsExactly(3);
    }
}

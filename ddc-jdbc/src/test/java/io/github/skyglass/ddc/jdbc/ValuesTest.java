package io.github.skyglass.ddc.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

class ValuesTest {
    private static final String ANSWER = "{\"status\":\"ok\",\"responseData\":{\"resultType\":\"resultSet\","
            + "\"resultSet\":{\"resultSetHandle\":7,\"hasMore\":true,\"columns\":[{\"name\":\"a\",\"precision\":10,"
            + "\"scale\":2.5,\"nullable\":false,\"big\":123456789012345678901234567890,\"none\":null}],"
            + "\"rows\":[[1,\"text\",250.00,true,false,null,[1,[2,null]],{\"k\":1},123456789012345678901234567890,"
            + "-9007199254740993]]}}}";

    @Test
    void readsAResultsRowsAsPlainValuesAndTheRestOfTheAnswerAsItsJson() {
        final JsonNode answer = Values.answer(ANSWER);
        final JsonNode resultSet = answer.path("responseData").path("resultSet");
        assertThat(answer.path("status").asString()).isEqualTo("ok");
        assertThat(resultSet.path("resultSetHandle").asInt()).isEqualTo(7);
        assertThat(resultSet.path("hasMore").asBoolean()).isTrue();
        final JsonNode column = resultSet.path("columns").get(0);
        assertThat(column.path("scale").decimalValue()).isEqualTo(new BigDecimal("2.5"));
        assertThat(column.path("big").bigIntegerValue()).isEqualTo(new BigInteger("123456789012345678901234567890"));
        assertThat(column.path("none").isNull()).isTrue();
        assertThat(column.path("nullable").asBoolean(true)).isFalse();

        final List<Object> row = Values.rows(resultSet.path("rows")).get(0);
        assertThat(row).containsExactly(1L, "text", new BigDecimal("250.00"), true, false, null,
                Arrays.asList(1L, Arrays.asList(2L, null)), Json.MAPPER.readTree("{\"k\":1}"),
                new BigInteger("123456789012345678901234567890"), -9007199254740993L);
        assertThat(Values.rows(Json.MAPPER.readTree(ANSWER).path("responseData").path("resultSet").path("rows")))
                .containsExactly(row);
        assertThat(Values.rows(Json.MAPPER.missingNode())).isEmpty();
    }

    @Test
    void convertsAJsonValueToThePlainValueItHolds() {
        assertThat(Values.of(null)).isNull();
        assertThat(Values.of(Json.MAPPER.readTree("1.5e0"))).isEqualTo(new BigDecimal("1.5e0"));
        assertThat(Values.of(Json.MAPPER.getNodeFactory().numberNode(1.5d))).isEqualTo(1.5d);
    }

    @Test
    void convertsAsTheJsonValuesWouldAndRefusesWhatTheyRefuse() {
        assertThat(Values.text(null)).isEmpty();
        assertThat(Values.text(new BigDecimal("1.50"))).isEqualTo("1.50");
        assertThat(Values.text(Json.MAPPER.readTree("{\"k\":1}"))).isEqualTo("{\"k\":1}");
        assertThat(Values.decimal(BigInteger.TEN)).isEqualTo(BigDecimal.TEN);
        assertThat(Values.decimal(7)).isEqualTo(BigDecimal.valueOf(7));
        assertThat(Values.decimal(1.5f)).isEqualTo(BigDecimal.valueOf(1.5));

        assertThat(Values.asDouble(null)).isZero();
        assertThat(Values.asDouble(" 1.5 ")).isEqualTo(1.5);
        assertThat(Values.asDouble(2L)).isEqualTo(2.0);
        assertThatThrownBy(() -> Values.asDouble("NaN")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Values.asDouble(true)).isInstanceOf(IllegalArgumentException.class);

        assertThat(Values.asBoolean(null)).isFalse();
        assertThat(Values.asBoolean(" true ")).isTrue();
        assertThat(Values.asBoolean("false")).isFalse();
        assertThat(Values.asBoolean(12L)).isTrue();
        assertThat(Values.asBoolean(BigInteger.ZERO)).isFalse();
        assertThatThrownBy(() -> Values.asBoolean("yes")).isInstanceOf(IllegalArgumentException.class);
        final BigDecimal fraction = new BigDecimal("1.5");
        assertThatThrownBy(() -> Values.asBoolean(fraction)).isInstanceOf(IllegalArgumentException.class);

        assertThat(Values.asLong(null)).isZero();
        assertThat(Values.asLong(BigInteger.TWO)).isEqualTo(2);
        assertThat(Values.asLong(new BigDecimal("1.9"))).isEqualTo(1);
        assertThat(Values.asLong(" 12 ")).isEqualTo(12);
        assertThatThrownBy(() -> Values.asLong(List.of())).isInstanceOf(IllegalArgumentException.class);
    }
}

package io.github.skyglass.ddc.jdbc;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import org.junit.jupiter.api.Test;

class ColumnTest {
    @Test
    void writesTimesAsPostgresqlsDriverDoes() {
        assertThat(Column.timeText("2026-12-08T09:59:30.250")).isEqualTo("2026-12-08 09:59:30.25");
        assertThat(Column.timeText("2026-12-08T09:59")).isEqualTo("2026-12-08T09:59".replace('T', ' '));
        assertThat(Column.timeText("09:59:30+01:00")).isEqualTo("09:59:30+01");
        assertThat(Column.timeText("09:59-03:30")).isEqualTo("09:59:00-03:30");
        assertThat(Column.timeText("09:59:30.500Z")).isEqualTo("09:59:30.5+00");
        final String instant = "2026-12-08T08:59:30.25Z";
        final String local = OffsetDateTime.parse(instant).atZoneSameInstant(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSx"));
        assertThat(Column.timeText(instant)).isEqualTo(local);
        assertThat(Column.timeText("2026-12-08T09:00Z")).startsWith("2026-12-08 ").contains(":00:00");
    }

    @Test
    void readsATimeOrTimestampWithAnOffsetAndNoSeconds() throws java.sql.SQLException {
        final Column at = new Column("at", java.sql.JDBCType.TIMESTAMP, "timestamptz", 35, 6, true);
        assertThat(at.timestamp(tools.jackson.databind.node.JsonNodeFactory.instance.stringNode("2026-12-08T09:00Z"))
                .toInstant()).isEqualTo(java.time.Instant.parse("2026-12-08T09:00:00Z"));
        final Column clock = new Column("clock", java.sql.JDBCType.TIME, "timetz", 21, 6, true);
        assertThat(clock.time(tools.jackson.databind.node.JsonNodeFactory.instance.stringNode("09:59+01:00"))
                .getTime()).isEqualTo(java.time.Instant.parse("1970-01-01T08:59:00Z").toEpochMilli());
    }

    private static final tools.jackson.databind.node.JsonNodeFactory JSON = tools.jackson.databind.node.JsonNodeFactory.instance;

    @Test
    void readsArraysBytesAndNumbersAsPostgresqlsDriverDoes() throws java.sql.SQLException {
        final Column ints = new Column("ids", java.sql.JDBCType.ARRAY, "_int4", 10, 0, true);
        assertThat(ints.className()).isEqualTo(java.sql.Array.class.getName());
        final tools.jackson.databind.node.ArrayNode nested = JSON.arrayNode().add(JSON.arrayNode().add(1).add(2))
                .add(JSON.arrayNode().add(true).addNull());
        assertThat(ints.string(Values.of(nested))).isEqualTo("{{1,2},{t,NULL}}");
        assertThat(ints.object(Values.of(nested))).isInstanceOf(java.sql.Array.class);
        assertThat(ints.array(Values.of(JSON.nullNode()), null)).isNull();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ints.array(Values.of(JSON.numberNode(1)), "1"))
                .isInstanceOf(java.sql.SQLDataException.class).hasMessageContaining("E-JDBC-11");
        final Column bytes = new Column("data", java.sql.JDBCType.BINARY, "bytea", 0, 0, true);
        assertThat(bytes.object(Values.of(JSON.stringNode("AQI=")))).isEqualTo(new byte[] { 1, 2 });
        assertThat(bytes.string(Values.of(JSON.stringNode("AQI=")))).isEqualTo("\\x0102");
        assertThat(bytes.string(Values.of(JSON.stringNode("not base64!")))).isEqualTo("not base64!");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> bytes.bytes(Values.of(JSON.stringNode("not base64!"))))
                .isInstanceOf(java.sql.SQLDataException.class);
        final Column text = new Column("owner", java.sql.JDBCType.VARCHAR, "text", 0, 0, true);
        assertThat(text.bytes(Values.of(JSON.stringNode("ab")))).isEqualTo(new byte[] { 'a', 'b' });
        assertThat(text.bytes(Values.of(JSON.nullNode()))).isNull();
        assertThat(text.decimal(Values.of(JSON.booleanNode(true)), "BigDecimal")).isEqualTo(java.math.BigDecimal.ONE);
        assertThat(text.decimal(Values.of(JSON.booleanNode(false)), "BigDecimal")).isEqualTo(java.math.BigDecimal.ZERO);
        assertThat(text.string(Values.of(JSON.booleanNode(false)))).isEqualTo("f");
    }
}

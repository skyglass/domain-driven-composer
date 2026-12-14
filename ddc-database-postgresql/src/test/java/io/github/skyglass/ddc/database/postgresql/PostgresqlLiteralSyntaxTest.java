package io.github.skyglass.ddc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.OptionalInt;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.skyglass.ddc.database.spi.StructureCatalog.ColumnType;
import io.github.skyglass.ddc.database.spi.StructureCatalog.TypeCategory;

/** The literals PostgreSQL 18 refuses in every session, and those it reads or may read (measured 2026-12-14). */
class PostgresqlLiteralSyntaxTest {

    // [utest -> dsn~intake-refuses-only-what-the-database-certainly-refuses~1]
    @ParameterizedTest(name = "{1} into {0} -> {2}")
    @CsvSource(delimiter = '|', quoteCharacter = '~', nullValues = "reads", textBlock = """
            int2        | 32768               | 22003
            int2        | -32768              | reads
            int4        | 99999999999         | 22003
            int4        | ' 7 '               | reads
            int4        | 7.5                 | 22P02
            int4        | .5                  | 22P02
            int4        | eleven              | 22P02
            int4        | ~~                  | 22P02
            int4        | 1_000               | reads
            int4        | 0x1F                | reads
            int8        | 9223372036854775808 | 22003
            numeric     | eleven              | 22P02
            numeric     | ' 10.50 '           | reads
            numeric     | NaN                 | reads
            float8      | -Infinity           | reads
            float8      | 1e400               | reads
            bool        | maybe               | 22P02
            bool        | o                   | 22P02
            bool        | of                  | reads
            bool        | ' TRUE '            | reads
            bool        | 1                   | reads
            bool        | 10                  | 22P02
            bool        | ~~                  | 22P02
            bool        | f                   | reads
            bool        | yes                 | reads
            bool        | n                   | reads
            bool        | off                 | reads
            bool        | 0                   | reads
            bool        | x                   | 22P02
            int2        | -32769              | 22003
            float4      | Infinity            | reads
            uuid        | not-a-uuid          | 22P02
            uuid        | {a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11} | reads
            uuid        | a0eebc999c0b4ef8bb6d6bb9bd380a1  | 22P02
            jsonb       | [1, 2,]             | 22P02
            jsonb       | {"a": [1, 2.5e3, null, true, "\\u00e9"]} | reads
            jsonb       | 01                  | 22P02
            json        | ~~                  | 22P02
            json        | '"x" '              | reads
            json        | {"a" 1}             | 22P02
            date        | 2026-13-01          | reads
            timestamptz | eleven              | reads
            text        | anything            | reads
            """)
    void refusesOnlyWhatEverySessionRefuses(final String type, final String literal, final String sqlState) {
        final ColumnType column = new ColumnType("pg_catalog", type, TypeCategory.OTHER, OptionalInt.empty());
        assertThat(PostgresqlLiteralSyntax.refusal(column, literal.replace("'", ""))).isEqualTo(
                java.util.Optional.ofNullable(sqlState));
    }

    @org.junit.jupiter.api.Test
    void readsJsonAsStrictlyAsPostgresql() {
        final ColumnType jsonb = new ColumnType("pg_catalog", "jsonb", TypeCategory.OTHER, OptionalInt.empty());
        for (final String valid : java.util.List.of("{}", "[ ]", "{\"a\": 1, \"b\": {\"c\": [false]}}",
                "\"\\u00e9\\n\\\"\\/\"", "-0.5E+3", "[".repeat(1100))) {
            assertThat(PostgresqlLiteralSyntax.refusal(jsonb, valid)).as(valid).isEmpty();
        }
        for (final String invalid : java.util.List.of("{1: 2}", "{\"a\": }", "{\"a\" 1}", "{\"a\": 1",
                "[1 2]", "\"abc", "\"a\tb\"", "\"\\q\"", "\"\\u12\"", "\"\\", "tru", "nul", "fals",
                "{", "{\"a\": 1,}", "[1,]", "1 2", "+1")) {
            assertThat(PostgresqlLiteralSyntax.refusal(jsonb, invalid)).as(invalid).contains("22P02");
        }
    }

    @ParameterizedTest(name = "{1} into {0}({2}) -> {3}")
    @CsvSource(delimiter = '|', quoteCharacter = '~', nullValues = "reads", textBlock = """
            varchar | DE89     | 3 | 22001
            varchar | ~DE   ~  | 3 | reads
            bpchar  | ~ab c~   | 3 | 22001
            varchar | ÄÖÜ      | 3 | reads
            varchar | ~ÄÖÜß~   | 3 | 22001
            """)
    void refusesAStringLongerThanItsColumnUnlessTheRestIsSpaces(final String type, final String literal,
            final int length, final String sqlState) {
        final ColumnType column = new ColumnType("pg_catalog", type, TypeCategory.STRING, OptionalInt.of(length));
        assertThat(PostgresqlLiteralSyntax.refusal(column, literal)).isEqualTo(java.util.Optional.ofNullable(
                sqlState));
    }

    @ParameterizedTest
    @CsvSource({"public, int4, eleven", "pg_catalog, varchar, abcdef"})
    void passesTheLiteralsOfTypesItHasNoRuleFor(final String schema, final String type, final String literal) {
        assertThat(PostgresqlLiteralSyntax.refusal(new ColumnType(schema, type, TypeCategory.OTHER,
                OptionalInt.empty()), literal)).isEmpty();
    }
}

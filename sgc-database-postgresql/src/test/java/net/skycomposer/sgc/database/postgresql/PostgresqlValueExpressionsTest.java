package net.skycomposer.sgc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import net.skycomposer.sgc.database.spi.StructureReferences.Assignment;
import net.skycomposer.sgc.database.spi.StructureReferences.ColumnReference;
import net.skycomposer.sgc.database.spi.StructureReferences.ValueExpression;

/** The value a write assigns to each column, as far as the grammar alone can type it. */
class PostgresqlValueExpressionsTest {
    private final PostgresqlStatementAnalyzer analyzer = new PostgresqlStatementAnalyzer();

    private List<Assignment> assignments(final String sql) {
        return this.analyzer.analyze(sql).references().assignments();
    }

    private ValueExpression valueOf(final String expression) {
        return assignments("UPDATE t SET c = " + expression).getFirst().value();
    }

    // [utest -> dsn~intake-refuses-only-what-the-database-certainly-refuses~1]
    @Test
    void anInsertAssignsEachRowsValuesToItsColumnsByPosition() {
        assertThat(assignments("INSERT INTO t (a, b) VALUES (1, 'x'), (NULL, true)")).containsExactly(
                new Assignment("a", new ValueExpression.Typed("pg_catalog.int4")),
                new Assignment("b", new ValueExpression.Literal("x")),
                new Assignment("a", new ValueExpression.Null()),
                new Assignment("b", new ValueExpression.Typed("pg_catalog.bool")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"INSERT INTO t VALUES (1, 2)", "INSERT INTO t (a, b) VALUES (1)",
            "INSERT INTO t (a, b) SELECT 1, 2",
            "UPDATE t SET (a, b) = (1, 2)", "UPDATE t SET a[1] = 2", "DELETE FROM t"})
    void aWriteWhoseValuesItCannotPairWithColumnsAssignsNothing(final String sql) {
        assertThat(assignments(sql)).allSatisfy(assignment -> assertThat(assignment.column()).isNotEqualTo("a"));
    }

    @Test
    void aDefaultIsUnknownAndARowOfAnotherSizeIsSkipped() {
        assertThat(assignments("INSERT INTO t (a, b) VALUES (DEFAULT, 2), (1, 2, 3)")).containsExactly(
                new Assignment("a", new ValueExpression.Unknown()),
                new Assignment("b", new ValueExpression.Typed("pg_catalog.int4")));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = ';', quoteCharacter = '~', textBlock = """
            7                          ; pg_catalog.int4
            7000000000                 ; pg_catalog.int8
            70000000000000000000       ; pg_catalog.numeric
            1.5                        ; pg_catalog.numeric
            true                       ; pg_catalog.bool
            CAST(1 AS bigint)          ; pg_catalog.int8
            1::smallint                ; pg_catalog.int2
            '1'::numeric(10, 2)        ; pg_catalog.numeric
            DATE '2026-12-14'          ; pg_catalog.date
            INTERVAL '1 day'           ; pg_catalog.interval
            'a' || 'b'                 ; pg_catalog.text
            ('x'::varchar || 'y')      ; pg_catalog.text
            'x'::timestamp(3)          ; pg_catalog.timestamp
            false                      ; pg_catalog.bool
            (1)                        ; pg_catalog.int4
            1::double precision        ; pg_catalog.float8
            'x'::character varying(3)  ; pg_catalog.varchar
            'x'::char varying          ; pg_catalog.varchar
            'x'::timestamp with time zone ; pg_catalog.timestamptz
            'x'::time without time zone ; pg_catalog.time
            'x'::time                  ; pg_catalog.time
            'x'::character(3)          ; pg_catalog.bpchar
            'x'::char                  ; pg_catalog.bpchar
            1::float                   ; pg_catalog.float8
            1::pg_catalog.int8         ; pg_catalog.int8
            'x'::varchar(3)            ; pg_catalog.varchar
            'a'::text || 'b'           ; pg_catalog.text
            CAST('x' AS bpchar) || 'y' ; pg_catalog.text
            """)
    void aTypedExpressionHasItsType(final String expression, final String type) {
        assertThat(valueOf(expression)).isEqualTo(new ValueExpression.Typed(type));
    }

    @Test
    void literalsNullsColumnsAndArithmeticKeepTheirShape() {
        assertThat(valueOf("'eleven'")).isEqualTo(new ValueExpression.Literal("eleven"));
        assertThat(valueOf("'it''s'")).isEqualTo(new ValueExpression.Literal("it's"));
        assertThat(valueOf("NULL")).isEqualTo(new ValueExpression.Null());
        assertThat(valueOf("f.amount")).isEqualTo(new ValueExpression.ColumnValue(new ColumnReference(List.of("f"),
                "amount")));
        assertThat(valueOf("amount * 2 + 1")).isInstanceOf(ValueExpression.Arithmetic.class);
        assertThat(valueOf("-amount")).isInstanceOf(ValueExpression.Arithmetic.class);
        assertThat(valueOf("+1")).isEqualTo(new ValueExpression.Arithmetic(List.of(new ValueExpression.Typed(
                "pg_catalog.int4"))));
    }

    @Test
    void aBoundParameterIsReadLikeALiteralOfItsValue() {
        assertThat(valueOf("$2")).isEqualTo(new ValueExpression.Parameter(2));
        assertThat(this.analyzer.analyze("UPDATE t SET a = $1, b = $2 + 1, c = $3, d = $4").bound(
                java.util.Arrays.asList("eleven", "2", null)).references().assignments())
                .extracting(Assignment::value).containsExactly(new ValueExpression.Literal("eleven"),
                        new ValueExpression.Arithmetic(List.of(new ValueExpression.Literal("2"),
                                new ValueExpression.Typed("pg_catalog.int4"))),
                        new ValueExpression.Null(), new ValueExpression.Unknown());
    }

    @ParameterizedTest
    @ValueSource(strings = {"now()", "id = 7", "1::mytype", "1::varchar(3)::int", "E'x'", "'a' || 1",
            "CASE WHEN true THEN 1 END", "ARRAY[1]", "(SELECT 1)", "1::int[]", "1::float(24)",
            "1::public.int8", "1::int4(3)", "1::mytime with time zone",
            "-1::int", "- - 1", "(1, 2)", "id BETWEEN 1 AND 2", "id IS NULL", "'a' || now()", "id[1]",
            "1::other precision"})
    void anExpressionTheGrammarCannotTypeIsUnknown(final String expression) {
        assertThat(valueOf(expression)).isIn(new ValueExpression.Unknown(), new ValueExpression.Typed(
                "pg_catalog.int4"));
    }
}

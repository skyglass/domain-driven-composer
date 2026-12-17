package net.skycomposer.sgc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import net.skycomposer.sgc.database.spi.RelationName;
import net.skycomposer.sgc.database.spi.StatementTooComplexException;
import net.skycomposer.sgc.database.spi.StructureReferences;
import net.skycomposer.sgc.database.spi.StructureReferences.ColumnReference;
import net.skycomposer.sgc.database.spi.StructureReferences.FunctionReference;
import net.skycomposer.sgc.database.spi.StructureReferences.ScopeItem;

class PostgresqlStructureReferencesTest {
    private static final ScopeItem TRANSFER = new ScopeItem(RelationName.of("transfers", "transfer"),
            Optional.empty());

    private final PostgresqlStatementAnalyzer analyzer = new PostgresqlStatementAnalyzer();

    private StructureReferences references(final String sql) {
        return this.analyzer.analyze(sql).references();
    }

    // [utest -> dsn~intake-refuses-only-what-the-database-certainly-refuses~1]
    @Test
    void anInsertNamesItsTargetAndTheColumnsItWrites() {
        final StructureReferences references = references(
                "INSERT INTO transfers.transfer (id, \"Amount\") VALUES (7, 10) RETURNING id");
        assertThat(references.resolvable()).isTrue();
        assertThat(references.target()).contains(TRANSFER);
        assertThat(references.targetColumns()).containsExactly("id", "Amount");
        assertThat(references.scope()).containsExactly(TRANSFER);
        assertThat(references.columns()).containsExactly(new ColumnReference(List.of(), "id"));
    }

    @Test
    void anUpdateNamesItsAssignedColumnsAndTheColumnsOfItsOwnScope() {
        final StructureReferences references = references("UPDATE transfers.transfer t SET amount = f.amount, "
                + "(id, note) = (1, 'x') FROM transfers.fee f WHERE t.id = 7 AND id IN (SELECT hidden FROM s.x)");
        assertThat(references.targetColumns()).containsExactly("amount", "id", "note");
        assertThat(references.scope()).containsExactly(
                new ScopeItem(RelationName.of("transfers", "transfer"), Optional.of("t")),
                new ScopeItem(RelationName.of("transfers", "fee"), Optional.of("f")));
        assertThat(references.columns()).containsExactly(new ColumnReference(List.of("f"), "amount"),
                new ColumnReference(List.of("t"), "id"), new ColumnReference(List.of(), "id"));
    }

    @Test
    void aDeleteMergesTheColumnsOfAJoinUsing() {
        final StructureReferences references = references(
                "DELETE FROM transfers.transfer USING transfers.fee JOIN transfers.limit_rule USING (id) WHERE id = 7");
        assertThat(references.mergedColumns()).containsExactly("id");
        assertThat(references.scope()).hasSize(3);
        assertThat(references.resolvable()).isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
        "WITH late AS (SELECT 7 AS colour) UPDATE transfers.transfer SET amount = 1 FROM late WHERE id = colour",
        "UPDATE transfers.transfer SET amount = 1 FROM (SELECT 7 AS colour) q WHERE id = colour",
        "UPDATE transfers.transfer SET amount = 1 FROM transfers.fee NATURAL JOIN transfers.limit_rule",
        "UPDATE transfers.transfer SET amount = 1 FROM transfers.fee AS f (a, b) WHERE a = 1",
        "INSERT INTO transfers.transfer (id) VALUES (7) ON CONFLICT (id) DO UPDATE SET amount = excluded.amount",
        "UPDATE transfers.transfer SET amount = 1 WHERE id = extract(year FROM now())"})
    void aScopeTheGrammarCannotModelIsNotResolvable(final String sql) {
        assertThat(references(sql).resolvable()).isFalse();
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void aWriteThatReadsThroughASubqueryOrACommonTableExpressionSaysSo() {
        assertThat(references("INSERT INTO transfers.transfer (id, amount) VALUES (7, 10)").subqueries()).isFalse();
        assertThat(references("UPDATE transfers.transfer SET amount = 1 WHERE id = 7").subqueries()).isFalse();
        assertThat(references("INSERT INTO transfers.transfer (id) SELECT id FROM transfers.transfer").subqueries())
                .isTrue();
        assertThat(references("INSERT INTO transfers.transfer (id) VALUES ((SELECT max(id) FROM transfers.transfer))")
                .subqueries()).isTrue();
        assertThat(references("UPDATE transfers.transfer SET amount = (SELECT max(amount) FROM transfers.transfer)")
                .subqueries()).isTrue();
        assertThat(references("WITH x AS (SELECT 1) DELETE FROM transfers.transfer").subqueries()).isTrue();
        assertThat(references("DELETE FROM transfers.transfer WHERE id = 7").bound(List.of()).subqueries()).isFalse();
        assertThat(references("DELETE FROM transfers.transfer WHERE id IN (SELECT 1)").bound(List.of()).subqueries())
                .isTrue();
    }

    @Test
    void aFieldSelectionAndAWholeRowAreNoColumnsOfTheirOwn() {
        assertThat(references("DELETE FROM transfers.transfer t WHERE t.* IS NULL RETURNING t.*").columns())
                .isEmpty();
    }

    @Test
    void functionCallsAreCountedWithTheirArguments() {
        final StructureReferences references = references("UPDATE transfers.transfer SET amount = round(amount, 2, 3)"
                + " + pg_catalog.abs(amount) + count(*) + make_interval(days => 1) + coalesce(amount, 0)"
                + " + percentile_cont(0.5) WITHIN GROUP (ORDER BY amount) + numeric(amount) + now()"
                + " + trim(BOTH 'x' FROM note) + left(note, 1)");
        assertThat(references.functions()).containsExactly(
                new FunctionReference(Optional.empty(), "round", 3, true, List.of()),
                new FunctionReference(Optional.of("pg_catalog"), "abs", 1, true, List.of("amount")),
                new FunctionReference(Optional.empty(), "count", 0, false, List.of()),
                new FunctionReference(Optional.empty(), "make_interval", 1, false, List.of()),
                new FunctionReference(Optional.empty(), "percentile_cont", 1, false, List.of()),
                new FunctionReference(Optional.empty(), "numeric", 1, true, List.of("amount")),
                new FunctionReference(Optional.empty(), "now", 0, true, List.of()),
                new FunctionReference(Optional.empty(), "left", 2, true, List.of()));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"SELECT * FROM transfers.transfer", "DELETE FROM a; DELETE FROM b", "TRUNCATE a",
        "SELECT * FROM transfers.transfer FOR UPDATE", "CREATE TABLE s.t AS SELECT 1"})
    void aStatementThatIsNotASingleWriteHasNoReferences(final String sql) {
        assertThat(references(sql)).isEqualTo(StructureReferences.none());
    }

    // [utest -> dsn~statement-nesting-limit-before-parsing~1]
    @Test
    void aStatementNestedDeeperThanTheLimitIsRefusedBeforeParsing() {
        final String nested = "SELECT " + "(".repeat(5) + "1" + ")".repeat(5);
        assertThat(this.analyzer.analyze(nested, 5).relations()).isEmpty();
        assertThatExceptionOfType(StatementTooComplexException.class).isThrownBy(() -> this.analyzer.analyze(nested, 4))
                .satisfies(refusal -> {
                    assertThat(refusal.depth()).isEqualTo(5);
                    assertThat(refusal.limit()).isEqualTo(4);
                });
    }

    @Test
    void caseExpressionsAndArraySubscriptsNestLikeBrackets() {
        assertThatExceptionOfType(StatementTooComplexException.class).isThrownBy(() -> this.analyzer.analyze(
                "SELECT CASE WHEN a[1] > 0 THEN (1) END", 1));
        assertThat(PostgresqlStatementAnalyzer.depth(new org.antlr.v4.runtime.CommonTokenStream(
                new net.skycomposer.sgc.database.postgresql.grammar.PostgresqlStatementLexer(
                        org.antlr.v4.runtime.CharStreams.fromString(") ) (1)"))) {
                    {
                        fill();
                    }
                }.getTokens(), 10)).isEqualTo(1);
    }

    @Test
    void anUnreadableStatementIsUnrecognizedAtAnyLimit() {
        assertThat(this.analyzer.analyze("SELECT 'unterminated", 3).kind().name()).isEqualTo("UNRECOGNIZED");
    }
}

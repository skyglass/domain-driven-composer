package net.skycomposer.sgc.gateway.access.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.RelationName;
import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.database.spi.StatementKind;
import net.skycomposer.sgc.database.spi.StructureReferences;
import net.skycomposer.sgc.database.spi.StructureReferences.ColumnReference;
import net.skycomposer.sgc.database.spi.StructureReferences.FunctionReference;
import net.skycomposer.sgc.database.spi.StructureReferences.ScopeItem;

class GrantedWriteTest {
    private static final RelationName PAYMENT = RelationName.of(null, "payment");
    private static final ScopeItem TARGET = new ScopeItem(PAYMENT, Optional.of("p"));

    private static StatementAnalysis analysis(final List<String> written, final List<ColumnReference> read,
            final List<FunctionReference> functions, final boolean subqueries, final RelationName... relations) {
        return new StatementAnalysis(StatementKind.WRITE, Set.of(relations), new StructureReferences(true,
                Optional.of(TARGET), written, List.of(TARGET), Set.of(), read, functions, List.of(), subqueries));
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void takesTheKindTheTableTheColumnsWrittenAndTheColumnsOfTheTargetRead() {
        final GrantedWrite write = GrantedWrite.from("/* sgc: async */ update payment p set amount = 1 where p.id = 7",
                "bank", analysis(List.of("amount"), List.of(new ColumnReference(List.of("p"), "id"),
                        new ColumnReference(List.of(), "note"), new ColumnReference(List.of("x"), "other")),
                        List.of(), false, PAYMENT)).orElseThrow();
        assertThat(write).isEqualTo(new GrantedWrite(GrantedWrite.Kind.UPDATE, "bank", "payment", List.of("amount"),
                Set.of("id", "note"), false, false, Set.of()));
        assertThat(write.undecidable()).isEmpty();
    }

    @Test
    void takesTheSchemaTheStatementNamesAndQualifiesItsFunctions() {
        final RelationName qualified = RelationName.of("ledger", "payment");
        final ScopeItem target = new ScopeItem(qualified, Optional.empty());
        final StatementAnalysis analysis = new StatementAnalysis(StatementKind.WRITE, Set.of(qualified),
                new StructureReferences(true, Optional.of(target), List.of(), List.of(target), Set.of(), List.of(),
                        List.of(new FunctionReference(Optional.of("ledger"), "fee", 1, true, List.of()),
                                new FunctionReference(Optional.empty(), "now", 0, true, List.of()))));
        final GrantedWrite write = GrantedWrite.from("DELETE FROM ledger.payment", "bank", analysis).orElseThrow();
        assertThat(write.kind()).isEqualTo(GrantedWrite.Kind.DELETE);
        assertThat(write.schema()).isEqualTo("ledger");
        assertThat(write.functions()).containsExactlyInAnyOrder("ledger.fee", "now");
        assertThat(write.undecidable()).isPresent();
    }

    @Test
    void aWriteThatReadsAnotherRelationOrASubqueryIsLeftToTheDatabase() {
        assertThat(GrantedWrite.from("INSERT INTO payment (id) VALUES (1)", "bank", analysis(List.of("id"), List.of(),
                List.of(), false, PAYMENT, RelationName.of(null, "rate"))).orElseThrow().undecidable()).isPresent();
        assertThat(GrantedWrite.from("INSERT INTO payment (id) VALUES (1)", "bank", analysis(List.of("id"), List.of(),
                List.of(), true, PAYMENT)).orElseThrow().undecidable()).isPresent();
    }

    @Test
    void aStatementWithoutAWriteVerbIsAMergeAndOneWithoutATargetIsNoWrite() {
        assertThat(GrantedWrite.from("MERGE INTO payment p USING x ON true WHEN MATCHED THEN DELETE", "bank",
                analysis(List.of(), List.of(), List.of(), false, PAYMENT)).orElseThrow().kind())
                .isEqualTo(GrantedWrite.Kind.MERGE);
        assertThat(GrantedWrite.from("SELECT 1", "bank", StatementAnalysis.unrecognized())).isEmpty();
        assertThat(GrantedWrite.from("WITH x AS (SELECT 7) UPDATE payment p SET amount = 1", "bank",
                analysis(List.of("amount"), List.of(), List.of(), true, PAYMENT)).orElseThrow().kind())
                .isEqualTo(GrantedWrite.Kind.UPDATE);
        assertThat(GrantedWrite.from("with x as (select 1) values (1)", "bank",
                analysis(List.of(), List.of(), List.of(), true, PAYMENT)).orElseThrow().kind())
                .isEqualTo(GrantedWrite.Kind.MERGE);
    }
}

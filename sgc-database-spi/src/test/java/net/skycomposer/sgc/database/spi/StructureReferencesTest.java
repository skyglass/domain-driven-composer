package net.skycomposer.sgc.database.spi;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.StructureReferences.Assignment;
import net.skycomposer.sgc.database.spi.StructureReferences.ValueExpression;

class StructureReferencesTest {
    @Test
    void boundValuesReplaceTheParametersOfTheAssignmentsAndKeepTheRest() {
        final StructureReferences references = new StructureReferences(true, Optional.empty(), List.of("a"), List.of(),
                Set.of(), List.of(), List.of(), List.of(new Assignment("a", new ValueExpression.Parameter(1)),
                        new Assignment("b", new ValueExpression.Arithmetic(List.of(new ValueExpression.Parameter(2)))),
                        new Assignment("c", new ValueExpression.Parameter(3)),
                        new Assignment("d", new ValueExpression.Typed("pg_catalog.int4"))));
        final StatementAnalysis analysis = new StatementAnalysis(StatementKind.WRITE, Set.of(), references, true)
                .bound(Arrays.asList("x", null));

        assertThat(analysis.plainWrite()).isTrue();
        assertThat(analysis.references().assignments()).extracting(Assignment::value).containsExactly(
                new ValueExpression.Literal("x"), new ValueExpression.Arithmetic(List.of(new ValueExpression.Null())),
                new ValueExpression.Unknown(), new ValueExpression.Typed("pg_catalog.int4"));
        assertThat(analysis.references().targetColumns()).containsExactly("a");
    }
}

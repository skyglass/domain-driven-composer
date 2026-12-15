package net.skycomposer.sgc.gateway.writeintake.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.RelationName;
import net.skycomposer.sgc.database.spi.SessionSearchPath;
import net.skycomposer.sgc.database.spi.StatementTooComplexException;
import net.skycomposer.sgc.database.spi.StructureCatalog.ColumnType;
import net.skycomposer.sgc.database.spi.StructureCatalog.FunctionArity;
import net.skycomposer.sgc.database.spi.StructureCatalog.RelationStructure;
import net.skycomposer.sgc.database.spi.StructureCatalog.TypeAssignments;
import net.skycomposer.sgc.database.spi.StructureReferences;
import net.skycomposer.sgc.database.spi.StructureReferences.ScopeItem;
import net.skycomposer.sgc.gateway.writeintake.application.port.CatalogStructures;
import net.skycomposer.sgc.gateway.writeintake.domain.IntakeRefusal;
import net.skycomposer.sgc.gateway.writeintake.domain.StructureLookup;
import net.skycomposer.sgc.gateway.writeintake.domain.StructureView;

class IntakeValidatorUseCaseTest {
    private static final SessionSearchPath PATH = new SessionSearchPath("public", List.of("public", "pg_catalog"));
    private static final ScopeItem TRANSFER = new ScopeItem(RelationName.of("transfers", "transfer"),
            Optional.empty());

    private final Catalog catalog = new Catalog();
    private final List<String> counted = new ArrayList<>();
    private final IntakeValidatorUseCase validator = new IntakeValidatorUseCase(this.catalog, this.counted::add);

    private static StructureReferences insert(final String... columns) {
        return new StructureReferences(true, Optional.of(TRANSFER), List.of(columns), List.of(TRANSFER), Set.of(),
                List.of(), List.of());
    }

    // [utest -> dsn~intake-refuses-only-what-the-database-certainly-refuses~1]
    @Test
    void aRefusalIsReadAgainOnceBeforeItStandsAndIsCounted() {
        this.catalog.columns = Set.of("id", "amount");
        final Optional<IntakeRefusal> refusal = this.validator.validate("rewind-bank", insert("id", "colour"), PATH);
        assertThat(refusal).hasValueSatisfying(refused -> {
            assertThat(refused.sqlState()).isEqualTo("42703");
            assertThat(refused.name()).isEqualTo("colour");
        });
        assertThat(this.catalog.views).containsExactly("view", "read again");
        assertThat(this.catalog.refused).containsExactly("rewind-bank colour");
        assertThat(this.counted).containsExactly("unknown-column");
    }

    @Test
    void aColumnTheCatalogKnowsWhenReadAgainPasses() {
        this.catalog.columns = Set.of("id", "amount");
        this.catalog.columnsReadAgain = Set.of("id", "amount", "note");
        assertThat(this.validator.validate("rewind-bank", insert("note"), PATH)).isEmpty();
        assertThat(this.counted).isEmpty();
    }

    @Test
    void aNameRefusedRecentlyIsNotReadAgain() {
        this.catalog.columns = Set.of("id");
        this.catalog.refused.add("rewind-bank colour");
        assertThat(this.validator.validate("rewind-bank", insert("colour"), PATH)).isPresent();
        assertThat(this.catalog.views).containsExactly("view");
    }

    @Test
    void aStatementWithoutATargetIsNotChecked() {
        assertThat(this.validator.validate("rewind-bank", StructureReferences.none(), PATH)).isEmpty();
        assertThat(this.catalog.views).isEmpty();
    }

    // [utest -> dsn~statement-nesting-limit-before-parsing~1]
    @Test
    void aStatementNestedTooDeeplyGetsSqlstate54001NamingTheLimitsSetting() {
        final IntakeRefusal refusal = this.validator.tooComplex(new StatementTooComplexException(201, 200));
        assertThat(refusal.sqlState()).isEqualTo("54001");
        assertThat(refusal.message()).startsWith("E-SGC-89:").contains("200")
                .contains("sgc.gateway.intake.max-expression-depth");
        assertThat(this.counted).containsExactly("nesting");
    }

    @Test
    void forgettingASchemaForgetsItInTheCache() {
        this.validator.forget("rewind-bank", Set.of("transfers"));
        assertThat(this.catalog.forgotten).containsExactly("rewind-bank [transfers]");
    }

    private static final class Catalog implements CatalogStructures {
        private Set<String> columns = Set.of();
        private Set<String> columnsReadAgain;
        private final List<String> views = new ArrayList<>();
        private final Set<String> refused = new HashSet<>();
        private final List<String> forgotten = new ArrayList<>();

        @Override
        public StructureView view(final String reference) {
            this.views.add("view");
            return view(this.columns);
        }

        @Override
        public StructureView readAgain(final StructureView view) {
            this.views.add("read again");
            return view(this.columnsReadAgain == null ? this.columns : this.columnsReadAgain);
        }

        private static StructureView view(final Set<String> columns) {
            return new StructureView() {
                @Override
                public StructureLookup<RelationStructure> relation(final String schema, final String name) {
                    return StructureLookup.found(new RelationStructure(schema, name, columns, Set.of()));
                }

                @Override
                public StructureLookup<List<FunctionArity>> functions(final String schema, final String name) {
                    return StructureLookup.missing();
                }

                @Override
                public StructureLookup<Boolean> type(final String schema, final String name) {
                    return StructureLookup.missing();
                }

                @Override
                public StructureLookup<TypeAssignments> assignments() {
                    return StructureLookup.unknown();
                }

                @Override
                public java.util.Optional<String> literalRefusal(final ColumnType column, final String literal) {
                    return java.util.Optional.empty();
                }
            };
        }

        @Override
        public boolean recentlyRefused(final String reference, final String name) {
            return this.refused.contains(reference + " " + name);
        }

        @Override
        public void refused(final String reference, final String name) {
            this.refused.add(reference + " " + name);
        }

        @Override
        public void forget(final String reference, final Set<String> schemas) {
            this.forgotten.add(reference + " " + schemas);
        }
    }
}

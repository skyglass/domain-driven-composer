package io.github.skyglass.ddc.composer.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.composer.domain.AggregateDescriptor;
import io.github.skyglass.ddc.composer.domain.DomainRuleViolation;
import io.github.skyglass.ddc.composer.domain.DomainSchema;
import io.github.skyglass.ddc.composer.domain.EventDescriptor;
import io.github.skyglass.ddc.composer.domain.FieldDescriptor;

class DomainSchemaCompilerUseCaseTest {
    private final List<DomainSchema> written = new ArrayList<>();
    private final DomainSchemaCompilerUseCase compiler = new DomainSchemaCompilerUseCase(this.written::add);

    @Test
    void writesTheSchemaOfValidDeclarationsSortedByName() {
        final List<DomainRuleViolation> refusals = this.compiler.compile(
                List.of(aggregate("Transfer", "transfer"), aggregate("Account", "account")),
                List.of(event("MoneyDeposited", "ledger"), event("AccountOpened", "ledger", "audit")));

        assertThat(refusals).isEmpty();
        assertThat(this.written).singleElement().satisfies(schema -> {
            assertThat(schema.aggregates()).extracting(AggregateDescriptor::name).containsExactly("account", "transfer");
            assertThat(schema.aggregates().getFirst().identity().name()).isEqualTo("id");
            assertThat(schema.aggregates().getFirst().fields()).extracting(FieldDescriptor::name).contains("balance");
            assertThat(schema.events()).extracting(EventDescriptor::name).containsExactly("AccountOpened",
                    "MoneyDeposited");
            assertThat(schema.channels()).containsExactly("audit", "ledger");
        });
    }

    @Test
    void reportsEveryRefusalOfOneBuildAndWritesNothing() {
        final List<DomainRuleViolation> refusals = this.compiler.compile(
                List.of(new AggregateDeclaration("Account", "account",
                        List.of(new FieldDeclaration("notes", "java.lang.StringBuilder", "", false))),
                        new AggregateDeclaration("Card", "card",
                                List.of(new FieldDeclaration("status", "java.lang.String", "", false)))),
                List.of(new EventDeclaration("CardIssued", "CardIssued", 1, "card",
                        List.of(new FieldDeclaration("limit", "java.math.BigDecimal", "", false)), List.of())));

        assertThat(refusals).extracting(refusal -> refusal.error().code()).containsExactly("E-COMP-2", "E-COMP-1",
                "E-COMP-3");
        assertThat(this.written).isEmpty();
    }

    @Test
    void checksTheIdentityOnlyOnceTheFieldsAreValid() {
        final List<DomainRuleViolation> refusals = this.compiler.compile(List.of(new AggregateDeclaration("Account",
                "account", List.of(new FieldDeclaration("id", "java.lang.Object", "", true)))), List.of());

        assertThat(refusals).extracting(refusal -> refusal.error().code()).containsExactly("E-COMP-2");
        assertThat(this.written).isEmpty();
    }

    private static AggregateDeclaration aggregate(final String className, final String name) {
        return new AggregateDeclaration(className, name, List.of(new FieldDeclaration("id", "java.lang.String", "", true),
                new FieldDeclaration("balance", "java.math.BigDecimal", "DECIMAL(12,2)", false)));
    }

    private static EventDeclaration event(final String name, final String... channels) {
        return new EventDeclaration(name, name, 1, "account",
                List.of(new FieldDeclaration("id", "java.lang.String", "", false)), List.of(channels));
    }
}

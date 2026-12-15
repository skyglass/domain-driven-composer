package net.skycomposer.sgc.composer.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.jmolecules.architecture.hexagonal.Application;

import net.skycomposer.sgc.composer.application.port.DomainSchemaWriter;
import net.skycomposer.sgc.composer.domain.AggregateDescriptor;
import net.skycomposer.sgc.composer.domain.DomainRuleViolation;
import net.skycomposer.sgc.composer.domain.DomainSchema;
import net.skycomposer.sgc.composer.domain.DomainType;
import net.skycomposer.sgc.composer.domain.EventDescriptor;
import net.skycomposer.sgc.composer.domain.FieldDescriptor;

/**
 * Compiles the aggregates and events a developer declared into the domain schema and writes it
 * ({@code uc~composition.domain-schema-compiler~1}). Every declaration is checked, so one build reports every refusal;
 * the schema is written only when there is none.
 */
@Application
public final class DomainSchemaCompilerUseCase {
    private final DomainSchemaWriter writer;

    /** @param writer where the schema is written */
    public DomainSchemaCompilerUseCase(final DomainSchemaWriter writer) {
        this.writer = Objects.requireNonNull(writer, "writer");
    }

    /**
     * @param aggregates the declared aggregates
     * @param events     the declared domain events
     * @return the refusals, each with the class or member it names; empty when the schema was written
     */
    // [impl -> dsn~build-time-repository-generation~1]
    public List<DomainRuleViolation> compile(final List<AggregateDeclaration> aggregates,
            final List<EventDeclaration> events) {
        final List<DomainRuleViolation> refusals = new ArrayList<>();
        final List<AggregateDescriptor> described = new ArrayList<>();
        for (final AggregateDeclaration aggregate : aggregates) {
            final int before = refusals.size();
            final List<FieldDescriptor> fields = fields(aggregate.className(), aggregate.fields(), refusals);
            if (refusals.size() > before) {
                // A refused field may be the identity: its identity is checked once its fields are fixed.
                continue;
            }
            try {
                described.add(AggregateDescriptor.describe(aggregate.className(), aggregate.name(), fields));
            } catch (final DomainRuleViolation refusal) {
                refusals.add(refusal);
            }
        }
        final List<EventDescriptor> recorded = events.stream()
                .map(event -> new EventDescriptor(event.name(), event.version(), event.aggregate(),
                        fields(event.className(), event.fields(), refusals), event.channels()))
                .toList();
        if (refusals.isEmpty()) {
            this.writer.write(new DomainSchema(described, recorded));
        }
        return List.copyOf(refusals);
    }

    private static List<FieldDescriptor> fields(final String className, final List<FieldDeclaration> declared,
            final List<DomainRuleViolation> refusals) {
        final List<FieldDescriptor> fields = new ArrayList<>();
        for (final FieldDeclaration field : declared) {
            try {
                fields.add(new FieldDescriptor(field.name(),
                        DomainType.of(className + "." + field.name(), field.javaType(), field.declaredType()),
                        field.identity()));
            } catch (final DomainRuleViolation refusal) {
                refusals.add(refusal);
            }
        }
        return fields;
    }
}

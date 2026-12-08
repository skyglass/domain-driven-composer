package io.github.skyglass.ddc.composer.domain;

import java.util.List;

import org.jmolecules.ddd.annotation.ValueObject;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * An aggregate in the domain schema: its name, its one identity, and its other domain fields
 * ({@code dom~aggregate-descriptor~1}).
 *
 * @param name     the aggregate's name, such as {@code account}
 * @param identity the field that names an instance
 * @param fields   the other domain fields, in the order they are declared
 */
@ValueObject
public record AggregateDescriptor(String name, FieldDescriptor identity, List<FieldDescriptor> fields) {
    /** @param fields the other domain fields, copied */
    public AggregateDescriptor {
        fields = List.copyOf(fields);
    }

    /**
     * Describes an aggregate from its declared fields, of which exactly one is its identity.
     *
     * @param className the class that declares the aggregate, such as {@code Account}
     * @param name      the aggregate's name
     * @param declared  every domain field, its identity among them
     * @return the aggregate
     * @throws DomainRuleViolation if no field or more than one field is the identity
     */
    // [impl -> dsn~build-time-repository-generation~1]
    public static AggregateDescriptor describe(final String className, final String name,
            final List<FieldDescriptor> declared) {
        final List<FieldDescriptor> identities = declared.stream().filter(FieldDescriptor::identity).toList();
        if (identities.isEmpty()) {
            throw new DomainRuleViolation(className, ErrorMessage.error("E-COMP-1")
                    .message("The aggregate {{className|uq}} has no identity.", className)
                    .mitigation("Annotate exactly one field of {{className|uq}} with @AggregateId.", className));
        }
        if (identities.size() > 1) {
            throw new DomainRuleViolation(className, ErrorMessage.error("E-COMP-6")
                    .message("The aggregate {{className|uq}} has {{count}} identities: {{names|uq}}.", className,
                            identities.size(), String.join(", ", identities.stream().map(FieldDescriptor::name).toList()))
                    .mitigation("Annotate exactly one field of {{className|uq}} with @AggregateId.", className));
        }
        return new AggregateDescriptor(name, identities.getFirst(),
                declared.stream().filter(field -> !field.identity()).toList());
    }
}

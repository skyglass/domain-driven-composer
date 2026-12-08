package io.github.skyglass.ddc.composer.application.service;

import java.util.List;

/**
 * An aggregate as the developer declared it.
 *
 * @param className the declaring class's simple name, such as {@code Account}
 * @param name      the aggregate's name, such as {@code account}
 * @param fields    its domain fields, identity included, in the order they are declared
 */
public record AggregateDeclaration(String className, String name, List<FieldDeclaration> fields) {
    /** @param fields its domain fields, copied */
    public AggregateDeclaration {
        fields = List.copyOf(fields);
    }
}

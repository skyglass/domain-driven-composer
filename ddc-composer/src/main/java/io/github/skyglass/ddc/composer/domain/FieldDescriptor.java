package io.github.skyglass.ddc.composer.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * A domain field of an aggregate or an event in the domain schema.
 *
 * @param name     the field's name
 * @param type     its domain type
 * @param identity whether it is the aggregate's identity
 */
@ValueObject
public record FieldDescriptor(String name, DomainType type, boolean identity) {
}

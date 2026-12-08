package io.github.skyglass.ddc.composer.domain;

import java.util.List;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * A domain event in the domain schema.
 *
 * @param name      the event's name, such as {@code AccountOpened}
 * @param version   its version, from 1
 * @param aggregate the name of the aggregate that records it
 * @param fields    its fields, in the order of its record components
 * @param channels  the channels it is sent to
 */
@ValueObject
public record EventDescriptor(String name, int version, String aggregate, List<FieldDescriptor> fields,
        List<String> channels) {
    /**
     * @param fields   its fields, copied
     * @param channels its channels, copied
     */
    public EventDescriptor {
        fields = List.copyOf(fields);
        channels = List.copyOf(channels);
    }
}

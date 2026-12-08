package io.github.skyglass.ddc.composer.application.service;

import java.util.List;

/**
 * A domain event as the developer declared it.
 *
 * @param className the record's simple name, such as {@code AccountOpened}
 * @param name      the event's name
 * @param version   its version
 * @param aggregate the name of the aggregate that records it
 * @param fields    its record components
 * @param channels  the channels it is sent to
 */
public record EventDeclaration(String className, String name, int version, String aggregate,
        List<FieldDeclaration> fields, List<String> channels) {
    /**
     * @param fields   its record components, copied
     * @param channels its channels, copied
     */
    public EventDeclaration {
        fields = List.copyOf(fields);
        channels = List.copyOf(channels);
    }
}

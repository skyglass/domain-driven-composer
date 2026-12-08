package io.github.skyglass.ddc.composer.domain;

import java.util.Comparator;
import java.util.List;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * The description of every aggregate, event, and channel of an application, which the composer writes as JSON
 * (ADR-72). Aggregates and events are sorted by name and channels are unique and sorted, so the same model always
 * gives the same schema.
 *
 * @param aggregates the aggregates
 * @param events     the domain events
 */
@ValueObject
public record DomainSchema(List<AggregateDescriptor> aggregates, List<EventDescriptor> events) {
    /**
     * @param aggregates the aggregates, sorted by name
     * @param events     the domain events, sorted by name and version
     */
    public DomainSchema {
        aggregates = aggregates.stream().sorted(Comparator.comparing(AggregateDescriptor::name)).toList();
        events = events.stream()
                .sorted(Comparator.comparing(EventDescriptor::name).thenComparingInt(EventDescriptor::version)).toList();
    }

    /** @return every channel an event is sent to, once each, sorted */
    public List<String> channels() {
        return this.events.stream().flatMap(event -> event.channels().stream()).distinct().sorted().toList();
    }
}

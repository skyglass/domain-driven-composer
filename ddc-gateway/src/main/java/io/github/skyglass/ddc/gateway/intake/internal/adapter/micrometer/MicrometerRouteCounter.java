package io.github.skyglass.ddc.gateway.intake.internal.adapter.micrometer;

import java.util.Set;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.gateway.intake.application.port.RouteCounter;
import io.github.skyglass.ddc.gateway.intake.domain.Route;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * Counts routes in the counter {@code ddc.gateway.statement.route}, tagged with the route and the schema.
 */
@SecondaryAdapter
@Component
class MicrometerRouteCounter implements RouteCounter {
    static final String NAME = "ddc.gateway.statement.route";

    private final MeterRegistry registry;

    MicrometerRouteCounter(final MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void count(final Route route, final Set<String> schemas) {
        schemas.forEach(schema -> this.registry.counter(NAME, "route", route.name(), "schema", schema).increment());
    }
}

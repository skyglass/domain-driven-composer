package io.github.skyglass.ddc.gateway.intake.internal.adapter.micrometer;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.gateway.intake.domain.Route;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class MicrometerRouteCounterTest {

    @Test
    void itCountsTheRouteOncePerSchema() {
        final SimpleMeterRegistry registry = new SimpleMeterRegistry();
        new MicrometerRouteCounter(registry).count(Route.PASS_THROUGH, Set.of("accounts", "reporting"));
        assertThat(registry.get(MicrometerRouteCounter.NAME).tags("route", "PASS_THROUGH", "schema", "accounts")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get(MicrometerRouteCounter.NAME).tags("route", "PASS_THROUGH", "schema", "reporting")
                .counter().count()).isEqualTo(1.0);
    }
}

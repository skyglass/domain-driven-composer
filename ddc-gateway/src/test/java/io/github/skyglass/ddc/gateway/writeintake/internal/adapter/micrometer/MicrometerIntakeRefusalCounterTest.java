package io.github.skyglass.ddc.gateway.writeintake.internal.adapter.micrometer;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class MicrometerIntakeRefusalCounterTest {
    @Test
    void countsEachRefusalUnderItsCheck() {
        final SimpleMeterRegistry registry = new SimpleMeterRegistry();
        new MicrometerIntakeRefusalCounter(registry).count("unknown-table");
        assertThat(registry.counter("ddc.intake.refused", "check", "unknown-table").count()).isEqualTo(1);
    }
}

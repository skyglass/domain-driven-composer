package io.github.skyglass.ddc.gateway.writeintake.internal.adapter.micrometer;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.gateway.writeintake.application.port.IntakeRefusalCounter;
import io.micrometer.core.instrument.MeterRegistry;

@SecondaryAdapter
@Component
class MicrometerIntakeRefusalCounter implements IntakeRefusalCounter {
    static final String NAME = "ddc.intake.refused";

    private final MeterRegistry registry;

    MicrometerIntakeRefusalCounter(final MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void count(final String check) {
        this.registry.counter(NAME, "check", check).increment();
    }
}

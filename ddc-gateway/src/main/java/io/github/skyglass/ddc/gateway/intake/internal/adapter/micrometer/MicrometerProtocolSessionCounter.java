package io.github.skyglass.ddc.gateway.intake.internal.adapter.micrometer;

import java.util.function.IntSupplier;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.gateway.intake.application.port.ProtocolSessionCounter;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/** Counts the protocol sessions in Micrometer, whose actuator and Prometheus endpoints the operator reads. */
@SecondaryAdapter
@Component
class MicrometerProtocolSessionCounter implements ProtocolSessionCounter {
    static final String OPEN = "ddc.gateway.protocol.sessions.open";
    static final String REFUSED = "ddc.gateway.protocol.sessions.refused";
    static final String LOGINS = "ddc.gateway.protocol.logins";
    static final String IDLE_CURSORS = "ddc.gateway.ws.idle-cursors";
    static final String PROTOCOL = "protocol";

    private final MeterRegistry registry;

    MicrometerProtocolSessionCounter(final MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void watchOpen(final String protocol, final IntSupplier openSessions) {
        Gauge.builder(OPEN, openSessions, IntSupplier::getAsInt).description("Open protocol sessions of the instance")
                .tag(PROTOCOL, protocol).register(this.registry);
    }

    @Override
    public void refused(final String protocol, final String reason) {
        Counter.builder(REFUSED).description("Protocol sessions the instance refused").tag(PROTOCOL, protocol)
                .tag("reason", reason)
                .register(this.registry).increment();
    }

    @Override
    public void login(final String protocol, final String kind, final boolean accepted) {
        Counter.builder(LOGINS).description("Protocol logins").tag(PROTOCOL, protocol).tag("kind", kind)
                .tag("outcome", accepted ? "accepted" : "refused").register(this.registry).increment();
    }

    @Override
    public void idleCursor(final String outcome) {
        Counter.builder(IDLE_CURSORS).description("Open results released or closed after their clients stopped "
                + "reading them").tag("outcome", outcome).register(this.registry).increment();
    }
}

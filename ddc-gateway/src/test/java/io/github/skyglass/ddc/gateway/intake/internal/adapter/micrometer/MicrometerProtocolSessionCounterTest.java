package io.github.skyglass.ddc.gateway.intake.internal.adapter.micrometer;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** The protocol's meters, by name and tags, as an operator reads them. */
class MicrometerProtocolSessionCounterTest {
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final MicrometerProtocolSessionCounter counter = new MicrometerProtocolSessionCounter(this.registry);

    @Test
    // [utest -> dsn~postgresql-protocol-entry-point~1]
    void countsOpenAndRefusedSessionsAndLoginsByKindAndOutcome() {
        final AtomicInteger open = new AtomicInteger(3);
        this.counter.watchOpen("postgresql", open::get);
        this.counter.refused("postgresql", "limit");
        this.counter.refused("postgresql", "limit");
        this.counter.refused("postgresql", "drain");
        this.counter.login("websocket", "token", true);
        this.counter.login("websocket", "password", false);
        this.counter.idleCursor("released");
        this.counter.idleCursor("closed");
        this.counter.idleCursor("closed");
        open.set(4);
        assertThat(this.registry.get("ddc.gateway.protocol.sessions.open").tag("protocol", "postgresql").gauge()
                .value()).isEqualTo(4);
        assertThat(this.registry.get("ddc.gateway.protocol.sessions.refused").tag("reason", "limit").counter().count())
                .isEqualTo(2);
        assertThat(this.registry.get("ddc.gateway.protocol.sessions.refused").tag("reason", "drain").counter().count())
                .isEqualTo(1);
        assertThat(this.registry.get("ddc.gateway.protocol.logins").tags("protocol", "websocket", "kind", "token", "outcome", "accepted")
                .counter().count()).isEqualTo(1);
        assertThat(this.registry.get("ddc.gateway.protocol.logins").tags("kind", "password", "outcome", "refused")
                .counter().count()).isEqualTo(1);
        assertThat(this.registry.get("ddc.gateway.ws.idle-cursors").tag("outcome", "released").counter().count())
                .isEqualTo(1);
        assertThat(this.registry.get("ddc.gateway.ws.idle-cursors").tag("outcome", "closed").counter().count())
                .isEqualTo(2);
    }
}

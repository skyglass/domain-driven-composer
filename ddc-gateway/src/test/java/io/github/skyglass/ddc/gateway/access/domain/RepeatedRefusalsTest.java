package io.github.skyglass.ddc.gateway.access.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class RepeatedRefusalsTest {
    @Test
    void forgetsClientsWithoutARecentRefusalWhenItCountsTooMany() {
        final RepeatedRefusals refusals = new RepeatedRefusals(2, Duration.ofSeconds(60));
        final Instant start = Instant.parse("2026-12-14T12:00:00Z");
        for (int client = 0; client <= RepeatedRefusals.MAX_CLIENTS; ++client) {
            refusals.refused("client-" + client, start);
        }
        assertThat(refusals.refused("late", start.plusSeconds(120))).isFalse();
        assertThat(refusals.refused("client-0", start.plusSeconds(121))).isFalse();
        assertThat(refusals.counted()).isEqualTo(2);
    }
}

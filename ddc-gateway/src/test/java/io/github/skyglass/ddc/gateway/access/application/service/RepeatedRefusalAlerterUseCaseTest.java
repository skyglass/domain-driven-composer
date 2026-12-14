package io.github.skyglass.ddc.gateway.access.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import io.github.skyglass.ddc.gateway.access.RecordingLog;

class RepeatedRefusalAlerterUseCaseTest {
    // [utest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void warnsOnceAndCountsWhenAClientIsRefusedTwentyTimesWithinAMinute() {
        final List<String> log = new ArrayList<>();
        final SimpleMeterRegistry registry = new SimpleMeterRegistry();
        final RepeatedRefusalAlerterUseCase alerter = new RepeatedRefusalAlerterUseCase(
                Clock.fixed(Instant.parse("2026-12-14T12:00:00Z"), ZoneOffset.UTC), registry, new RecordingLog(log));
        for (int refusal = 1; refusal < RepeatedRefusalAlerterUseCase.THRESHOLD; ++refusal) {
            alerter.refused("reports-script");
        }
        assertThat(log).isEmpty();
        alerter.refused("reports-script");
        alerter.refused("reports-script");
        assertThat(log).singleElement().asString().contains("W-DDC-78").contains("reports-script");
        assertThat(registry.get("ddc.gateway.login.repeated-refusals").counter().count()).isEqualTo(1);
    }
}

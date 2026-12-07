package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

class ProcessedModuleEventsTest {
    private static final ModuleEvent EVENT = () -> UUID.fromString("00000000-0000-0000-0000-000000000001");
    private final JdbcClient jdbc = mock(JdbcClient.class, RETURNS_DEEP_STUBS);
    private final ProcessedModuleEvents marks = new ProcessedModuleEvents(jdbc,
            Clock.fixed(Instant.parse("2026-12-07T12:00:00Z"), ZoneOffset.UTC));

    // [utest -> dsn~module-events-in-the-publication-registry~1]
    @Test
    void writesTheMarkOfAFirstDelivery() {
        when(jdbc.sql(startsWith("SELECT")).params(any(Object[].class)).query(Long.class).single()).thenReturn(0L);
        assertThat(marks.markProcessed("listener", EVENT)).isTrue();
        verify(jdbc).sql(startsWith("INSERT"));
    }

    // [utest -> dsn~module-events-in-the-publication-registry~1]
    @Test
    void writesNothingForARedelivery() {
        when(jdbc.sql(startsWith("SELECT")).params(any(Object[].class)).query(Long.class).single()).thenReturn(1L);
        assertThat(marks.markProcessed("listener", EVENT)).isFalse();
        verify(jdbc, never()).sql(startsWith("INSERT"));
    }
}

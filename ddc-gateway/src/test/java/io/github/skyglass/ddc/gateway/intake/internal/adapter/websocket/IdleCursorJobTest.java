package io.github.skyglass.ddc.gateway.intake.internal.adapter.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import io.github.skyglass.ddc.gateway.InstanceJobRegistrar;

class IdleCursorJobTest {
    // [utest -> dsn~autocommit-results-stream-with-a-cursor~1]
    @Test
    void checksTheInstancesOwnSessionsAtTheConnectorsInterval() throws Exception {
        final InstanceJobRegistrar registrar = mock(InstanceJobRegistrar.class);
        final WebSocketConnector connector = mock(WebSocketConnector.class);
        final AutoCloseable registration = mock(AutoCloseable.class);
        when(connector.idleCursorCheck()).thenReturn(Duration.ofSeconds(10));
        final ArgumentCaptor<Runnable> job = ArgumentCaptor.forClass(Runnable.class);
        when(registrar.register(eq(IdleCursorJob.NAME), eq(Duration.ofSeconds(10)), eq(Duration.ofSeconds(30)),
                job.capture())).thenReturn(registration);
        assertThat(new IdleCursorJob().idleCursors(registrar, connector)).isSameAs(registration);
        job.getValue().run();
        verify(connector).releaseIdleResults(any(Instant.class));
    }
}

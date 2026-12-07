package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.jetty.http2.server.HTTP2CServerConnectionFactory;
import org.eclipse.jetty.io.WindowRateControl;
import org.eclipse.jetty.server.HttpConfiguration;
import org.eclipse.jetty.server.HttpConnectionFactory;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.util.unit.DataSize;

class Http2ServerConfigurationTest {
    private final Http2ServerConfiguration configuration = new Http2ServerConfiguration();

    // [utest -> dsn~web-server-jetty-behind-traefik~1]
    @Test
    void appliesTheHttp2LimitsToEveryH2cConnector() {
        final Server server = new Server();
        final HttpConfiguration http = new HttpConfiguration();
        final HTTP2CServerConnectionFactory h2c = new HTTP2CServerConnectionFactory(http);
        server.addConnector(new ServerConnector(server, new HttpConnectionFactory(http), h2c));
        server.addConnector(new ServerConnector(server, new HttpConnectionFactory(http)));
        this.configuration.http2ServerSettings(128, 16, 10_000, DataSize.ofMegabytes(2), DataSize.ofMegabytes(16))
                .customize(server);
        assertThat(h2c.getMaxConcurrentStreams()).isEqualTo(128);
        assertThat(h2c.getMaxSettingsKeys()).isEqualTo(16);
        assertThat(h2c.getRateControlFactory()).isInstanceOf(WindowRateControl.Factory.class);
        assertThat(h2c.getInitialStreamRecvWindow()).isEqualTo(2 * 1024 * 1024);
        assertThat(h2c.getInitialSessionRecvWindow()).isEqualTo(16 * 1024 * 1024);
    }

    // [utest -> dsn~web-server-jetty-behind-traefik~1]
    @Test
    void reportsReadinessDownAndFinishesTheStopAfterTheDelayOnTheScheduler() {
        final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        final TaskScheduler scheduler = mock(TaskScheduler.class);
        final SmartLifecycle drain = drain(publisher, Duration.ofSeconds(10), scheduler);
        drain.start();
        final AtomicBoolean stopped = new AtomicBoolean();
        final Instant before = Instant.now();
        drain.stop(() -> stopped.set(true));
        verify(publisher).publishEvent(readiness(ReadinessState.REFUSING_TRAFFIC));
        final ArgumentCaptor<Runnable> finish = ArgumentCaptor.forClass(Runnable.class);
        final ArgumentCaptor<Instant> at = ArgumentCaptor.forClass(Instant.class);
        verify(scheduler).schedule(finish.capture(), at.capture());
        assertThat(at.getValue()).isAfterOrEqualTo(before.plusSeconds(10));
        assertThat(drain.isRunning()).isTrue();
        assertThat(stopped).isFalse();
        finish.getValue().run();
        assertThat(drain.isRunning()).isFalse();
        assertThat(stopped).isTrue();
    }

    // [utest -> dsn~web-server-jetty-behind-traefik~1]
    @Test
    void takesTrafficAgainWhenStartedAfterADrain() {
        final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        final SmartLifecycle drain = drain(publisher, Duration.ZERO, null);
        drain.start();
        verify(publisher, never()).publishEvent(readiness(ReadinessState.ACCEPTING_TRAFFIC));
        drain.stop(() -> { });
        drain.start();
        verify(publisher).publishEvent(readiness(ReadinessState.ACCEPTING_TRAFFIC));
        assertThat(drain.isRunning()).isTrue();
    }

    // [utest -> dsn~web-server-jetty-behind-traefik~1]
    @Test
    void waitsOnTheClosingThreadWhenTheSchedulerRefuses() {
        final TaskScheduler scheduler = mock(TaskScheduler.class);
        when(scheduler.schedule(any(Runnable.class), any(Instant.class)))
                .thenThrow(new TaskRejectedException("closing"));
        final SmartLifecycle drain = drain(mock(ApplicationEventPublisher.class), Duration.ofMillis(1), scheduler);
        drain.start();
        final AtomicBoolean stopped = new AtomicBoolean();
        drain.stop(() -> stopped.set(true));
        assertThat(stopped).isTrue();
        assertThat(drain.isRunning()).isFalse();
    }

    @Test
    void stopsLastAndStopsAtOnceWithoutACallback() {
        final SmartLifecycle drain = drain(mock(ApplicationEventPublisher.class), Duration.ZERO, null);
        drain.start();
        drain.stop();
        assertThat(drain.isRunning()).isFalse();
        assertThat(drain.getPhase()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void keepsTheInterruptWhenInterruptedWhileWaiting() {
        final SmartLifecycle drain = drain(mock(ApplicationEventPublisher.class), Duration.ofSeconds(10), null);
        Thread.currentThread().interrupt();
        try {
            drain.stop(() -> { });
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }

    @SuppressWarnings("unchecked")
    private SmartLifecycle drain(final ApplicationEventPublisher publisher, final Duration delay,
            final TaskScheduler scheduler) {
        final ObjectProvider<TaskScheduler> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(scheduler);
        return this.configuration.readinessDrain(publisher, delay, provider);
    }

    private static ApplicationEvent readiness(final ReadinessState state) {
        return argThat(event -> event instanceof AvailabilityChangeEvent<?> change && change.getState() == state);
    }
}

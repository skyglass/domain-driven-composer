package io.github.skyglass.ddc.gateway;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.jetty.http2.server.HTTP2CServerConnectionFactory;
import org.eclipse.jetty.io.WindowRateControl;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.jetty.JettyServerCustomizer;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.util.unit.DataSize;

/**
 * HTTP/2 settings of the embedded Jetty (ADR-132). The stream limit keeps service fair for the connections Traefik
 * multiplexes, and the receive windows let a large request arrive without waiting a round trip for a window update.
 */
@Configuration(proxyBeanMethods = false)
public class Http2ServerConfiguration {
    /**
     * @param maxConcurrentStreams maximum HTTP/2 streams per connection
     * @param maxSettingsKeys maximum entries in one client SETTINGS frame
     * @param maxFramesPerSecond maximum HTTP/2 frames from one connection per second
     * @param streamReceiveWindow initial flow-control window of each request stream
     * @param sessionReceiveWindow initial flow-control window of each connection, shared by its streams
     * @return the customizer of every HTTP/2 connector
     */
    // [impl -> dsn~web-server-jetty-behind-traefik~1]
    @Bean
    public JettyServerCustomizer http2ServerSettings(
            @Value("${ddc.gateway.http2.max-concurrent-streams:128}") final int maxConcurrentStreams,
            @Value("${ddc.gateway.http2.max-settings-keys:16}") final int maxSettingsKeys,
            @Value("${ddc.gateway.http2.max-frames-per-second:10000}") final int maxFramesPerSecond,
            @Value("${ddc.gateway.http2.stream-receive-window:2MB}") final DataSize streamReceiveWindow,
            @Value("${ddc.gateway.http2.session-receive-window:16MB}") final DataSize sessionReceiveWindow) {
        return server -> {
            for (final var connector : server.getConnectors()) {
                final var http2 = connector.getConnectionFactory(HTTP2CServerConnectionFactory.class);
                if (http2 != null) {
                    http2.setMaxConcurrentStreams(maxConcurrentStreams);
                    http2.setMaxSettingsKeys(maxSettingsKeys);
                    http2.setRateControlFactory(new WindowRateControl.Factory(maxFramesPerSecond));
                    http2.setInitialStreamRecvWindow(Math.toIntExact(streamReceiveWindow.toBytes()));
                    http2.setInitialSessionRecvWindow(Math.toIntExact(sessionReceiveWindow.toBytes()));
                }
            }
        };
    }

    /**
     * Publishes readiness down before the web server drains. Jetty has no supported API to send GOAWAY to its live
     * HTTP/2 sessions, so Traefik observes the readiness endpoint and stops choosing the instance instead.
     *
     * @param publisher publishes the Spring Boot readiness state
     * @param delay time reserved for Traefik to observe readiness down
     * @param scheduler the shared scheduler, which completes the drain after the delay (ADR-55), when there is one
     * @return the shutdown lifecycle that delays the web-server drain
     */
    // [impl -> dsn~web-server-jetty-behind-traefik~1]
    @Bean
    public SmartLifecycle readinessDrain(final ApplicationEventPublisher publisher,
            @Value("${ddc.gateway.shutdown.readiness-drain:10s}") final Duration delay,
            final ObjectProvider<TaskScheduler> scheduler) {
        return new ReadinessDrain(publisher, delay, scheduler.getIfAvailable());
    }

    /**
     * The lifecycle that reports readiness down and finishes stopping after the drain delay.
     */
    static final class ReadinessDrain implements SmartLifecycle {
        private final ApplicationEventPublisher publisher;
        private final Duration delay;
        private final TaskScheduler scheduler;
        private final AtomicBoolean running = new AtomicBoolean();
        private final AtomicBoolean drained = new AtomicBoolean();

        ReadinessDrain(final ApplicationEventPublisher publisher, final Duration delay, final TaskScheduler scheduler) {
            this.publisher = publisher;
            this.delay = delay;
            this.scheduler = scheduler;
        }

        @Override
        public void start() {
            this.running.set(true);
            // A lifecycle started again after a drain takes traffic again: Spring Boot reports readiness up only once,
            // and the test framework stops and starts a cached context it pauses.
            if (this.drained.getAndSet(false)) {
                AvailabilityChangeEvent.publish(this.publisher, this, ReadinessState.ACCEPTING_TRAFFIC);
            }
        }

        @Override
        public void stop(final Runnable callback) {
            AvailabilityChangeEvent.publish(this.publisher, this, ReadinessState.REFUSING_TRAFFIC);
            this.drained.set(true);
            final Runnable finish = () -> {
                this.running.set(false);
                callback.run();
            };
            if (this.scheduler == null) {
                waitFor(this.delay);
                finish.run();
                return;
            }
            try {
                // A delayed task on the shared scheduler, not a thread that sleeps (ADR-55).
                this.scheduler.schedule(finish, Instant.now().plus(this.delay));
            } catch (final TaskRejectedException _) {
                // A closing application: the scheduler takes no new task once the context closes, so the drain waits
                // here, on the closing thread, and Traefik still gets its interval before the web server stops.
                waitFor(this.delay);
                finish.run();
            }
        }

        @Override
        public void stop() {
            this.running.set(false);
        }

        @Override
        public boolean isRunning() {
            return this.running.get();
        }

        @Override
        public int getPhase() {
            return Integer.MAX_VALUE;
        }

        private static void waitFor(final Duration delay) {
            try {
                Thread.sleep(delay);
            } catch (final InterruptedException _) {
                Thread.currentThread().interrupt();
            }
        }
    }
}

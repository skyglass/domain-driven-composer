package io.github.skyglass.ddc.gateway.intake.internal.adapter.websocket;

import java.time.Instant;

import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.skyglass.ddc.gateway.InstanceJobRegistrar;

/**
 * Releases the open results of WebSocket sessions whose clients stopped reading them, as an instance job on the shared
 * scheduler (ADR-158, ADR-187): each instance checks only its own sessions.
 */
@Configuration(proxyBeanMethods = false)
@PrimaryAdapter
@ConditionalOnProperty("ddc.gateway.protocol.keystore")
public class IdleCursorJob {
    /** The name of the job. */
    public static final String NAME = "websocket-idle-cursors";

    /**
     * @param registrar the registrar of instance jobs
     * @param connector the WebSocket connector, which knows its sessions
     * @return the job, closed with the application
     */
    // [impl -> dsn~autocommit-results-stream-with-a-cursor~1]
    @Bean(destroyMethod = "close")
    AutoCloseable idleCursors(final InstanceJobRegistrar registrar, final WebSocketConnector connector) {
        return registrar.register(NAME, connector.idleCursorCheck(), connector.idleCursorCheck().multipliedBy(3),
                () -> connector.releaseIdleResults(Instant.now()));
    }
}

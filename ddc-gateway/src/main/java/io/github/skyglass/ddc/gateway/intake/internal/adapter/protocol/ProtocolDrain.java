package io.github.skyglass.ddc.gateway.intake.internal.adapter.protocol;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.gateway.intake.application.service.ProtocolSessionKeeperUseCase;

/**
 * Drains the protocol sessions when the instance stops (ADR-181): the connector stops accepting, so Traefik's TCP
 * health check sends new sessions elsewhere; idle sessions end at once with {@code 57P01}, and a session in a
 * transaction ends when its transaction ends or at the drain deadline. It stops in the phase of the readiness drain,
 * before Jetty, and waits on one of the connector's threads, so both drains run at the same time; the shared scheduler
 * takes no task while the application closes.
 */
@PrimaryAdapter
@Component
@ConditionalOnProperty("ddc.gateway.protocol.keystore")
class ProtocolDrain implements SmartLifecycle {
    /** How much later than the deadline the wait ends, so that the keeper's clock has reached it. */
    static final Duration PAST_THE_DEADLINE = Duration.ofMillis(10);
    /** How long the ended sessions may take to close their connections after the deadline. */
    static final Duration CLOSING = Duration.ofSeconds(2);

    private final ProtocolConnector connector;
    private final ProtocolSessionKeeperUseCase keeper;
    private final AtomicBoolean running = new AtomicBoolean();

    ProtocolDrain(final ProtocolConnector connector, final ProtocolSessionKeeperUseCase keeper) {
        this.connector = connector;
        this.keeper = keeper;
    }

    @Override
    public void start() {
        // A context the test framework paused starts again, and Jetty opens the port again.
        this.keeper.resume();
        this.running.set(true);
    }

    @Override
    // [impl -> dsn~postgresql-protocol-entry-point~1]
    public void stop(final Runnable callback) {
        this.connector.stopAccepting();
        this.keeper.drain();
        final Runnable finish = () -> {
            awaitDrained();
            this.running.set(false);
            callback.run();
        };
        try {
            this.connector.threads().execute(finish);
        } catch (final RejectedExecutionException _) {
            finish.run();
        }
    }

    @Override
    public void stop() {
        this.connector.stopAccepting();
        this.keeper.drain();
        awaitDrained();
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

    /** Waits until the last session ended or the deadline came, ends the rest, and waits for them to close. */
    void awaitDrained() {
        final Instant deadline = this.keeper.drainDeadline().orElseGet(Instant::now);
        if (!await(Duration.between(Instant.now(), deadline).plus(PAST_THE_DEADLINE))) {
            this.keeper.endDue();
            await(CLOSING);
        }
    }

    private boolean await(final Duration timeout) {
        try {
            this.keeper.drained().get(Math.max(0, timeout.toMillis()), TimeUnit.MILLISECONDS);
            return true;
        } catch (final TimeoutException | ExecutionException _) {
            return false;
        } catch (final InterruptedException _) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}

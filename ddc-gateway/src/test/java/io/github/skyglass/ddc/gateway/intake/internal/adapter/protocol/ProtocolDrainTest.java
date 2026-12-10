package io.github.skyglass.ddc.gateway.intake.internal.adapter.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.SessionLease;
import io.github.skyglass.ddc.gateway.intake.application.service.ProtocolSessionKeeperUseCase;
import io.github.skyglass.ddc.gateway.intake.domain.ProtocolSessions;

/** The drain's lifecycle: it stops accepting, waits for the sessions, ends the rest at the deadline, and resumes. */
class ProtocolDrainTest {
    private final ProtocolConnector connector = mock(ProtocolConnector.class);
    private final ProtocolSessionKeeperUseCase keeper = new ProtocolSessionKeeperUseCase(
            new ProtocolSessions(5, Duration.ofMillis(200)), Clock.systemUTC());
    private final ProtocolDrain drain = new ProtocolDrain(this.connector, this.keeper);

    @Test
    void runsInThePhaseOfTheReadinessDrainAndResumesWhenItStarts() {
        assertThat(this.drain.getPhase()).isEqualTo(Integer.MAX_VALUE);
        this.drain.start();
        assertThat(this.drain.isRunning()).isTrue();
    }

    @Test
    // [utest -> dsn~postgresql-protocol-entry-point~1]
    void stopsAcceptingAndCallsBackOnTheConnectorsThreadOnceTheSessionsEnded() {
        when(this.connector.threads()).thenReturn(Runnable::run);
        final SessionLease idle = this.keeper.lease("postgresql");
        idle.end().thenRun(idle::close);
        this.drain.start();
        final CompletableFuture<Void> stopped = new CompletableFuture<>();
        this.drain.stop(() -> stopped.complete(null));
        verify(this.connector).stopAccepting();
        assertThat(stopped).isDone();
        assertThat(this.drain.isRunning()).isFalse();
    }

    @Test
    void endsASessionStillInATransactionAtTheDeadlineAndWaitsOnTheClosingThreadWhenTheThreadsRefuse() {
        when(this.connector.threads()).thenReturn(task -> {
            throw new RejectedExecutionException("stopped");
        });
        final SessionLease working = this.keeper.lease("postgresql");
        working.inTransaction(true);
        working.end().thenRun(working::close);
        final CompletableFuture<Void> stopped = new CompletableFuture<>();
        this.drain.stop(() -> stopped.complete(null));
        assertThat(working.end()).isCompleted();
        assertThat(stopped).isDone();
    }

    @Test
    void waitsSynchronouslyWhenStoppedWithoutACallback() {
        final SessionLease working = this.keeper.lease("postgresql");
        working.inTransaction(true);
        this.drain.stop();
        verify(this.connector).stopAccepting();
        assertThat(working.end()).isCompleted();
        assertThat(this.keeper.drained()).isNotDone();
    }

    @Test
    void givesUpWaitingWhenInterrupted() {
        final SessionLease working = this.keeper.lease("postgresql");
        working.inTransaction(true);
        this.keeper.drain();
        Thread.currentThread().interrupt();
        this.drain.awaitDrained();
        assertThat(Thread.interrupted()).isTrue();
    }
}

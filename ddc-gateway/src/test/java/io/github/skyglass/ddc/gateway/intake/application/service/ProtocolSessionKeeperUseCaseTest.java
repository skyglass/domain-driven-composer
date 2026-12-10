package io.github.skyglass.ddc.gateway.intake.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.GatewayAnswer;
import io.github.skyglass.ddc.database.spi.SessionLease;
import io.github.skyglass.ddc.gateway.intake.application.port.ProtocolSessionCounter;
import io.github.skyglass.ddc.gateway.intake.domain.ProtocolSessions;

/** The keeper's bookkeeping of leases on a clock the test moves; the rules are the domain class's scenarios. */
class ProtocolSessionKeeperUseCaseTest {
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-10T10:00:00Z"));
    private final InstantSource clock = this.now::get;
    private final ProtocolSessionKeeperUseCase keeper = new ProtocolSessionKeeperUseCase(
            new ProtocolSessions(2, Duration.ofSeconds(20)), this.clock);

    @Test
    // [utest -> dsn~postgresql-protocol-entry-point~1]
    void refusesALeaseAboveTheLimitAndLeasesAgainWhenOneCloses() {
        final SessionLease first = this.keeper.lease();
        this.keeper.lease();
        final SessionLease third = this.keeper.lease();
        assertThat(first.refusal()).isEmpty();
        assertThat(third.refusal()).map(GatewayAnswer.Refused::sqlState).contains("53300");
        assertThat(third.end()).isCompletedWithValue(third.refusal().orElseThrow());
        third.inTransaction(true);
        third.close();
        assertThat(this.keeper.openSessions()).isEqualTo(2);
        first.close();
        assertThat(this.keeper.lease().refusal()).isEmpty();
    }

    @Test
    void endsIdleSessionsAtOnceAndRefusesNewOnesWhenItDrains() {
        final SessionLease idle = this.keeper.lease();
        final SessionLease working = this.keeper.lease();
        working.inTransaction(true);
        this.keeper.drain();
        assertThat(idle.end()).isCompleted();
        assertThat(idle.end().join().sqlState()).isEqualTo("57P01");
        assertThat(working.end()).isNotDone();
        assertThat(this.keeper.lease().refusal()).map(GatewayAnswer.Refused::sqlState).contains("57P01");
    }

    @Test
    void endsASessionWhenItsTransactionEndsDuringTheDrain() {
        final SessionLease working = this.keeper.lease();
        working.inTransaction(true);
        this.keeper.drain();
        this.now.set(this.now.get().plusSeconds(10));
        working.inTransaction(false);
        assertThat(working.end()).isCompleted();
    }

    @Test
    void endsASessionStillInATransactionAtTheDeadline() {
        final SessionLease working = this.keeper.lease();
        working.inTransaction(true);
        this.keeper.drain();
        assertThat(this.keeper.drainDeadline()).contains(Instant.parse("2026-12-10T10:00:20Z"));
        this.now.set(this.now.get().plusSeconds(19));
        this.keeper.endDue();
        assertThat(working.end()).isNotDone();
        this.now.set(this.now.get().plusSeconds(1));
        this.keeper.endDue();
        assertThat(working.end()).isCompleted();
    }

    @Test
    void isDrainedWhenTheLastSessionCloses() {
        final SessionLease lease = this.keeper.lease();
        this.keeper.drain();
        assertThat(this.keeper.drained()).isNotDone();
        lease.close();
        lease.close();
        assertThat(this.keeper.drained()).isDone();
        assertThat(this.keeper.openSessions()).isZero();
    }

    @Test
    void isDrainedAtOnceWithoutSessionsAndChangesNothingOnASecondDrain() {
        this.keeper.drain();
        final Instant deadline = this.keeper.drainDeadline().orElseThrow();
        this.now.set(this.now.get().plusSeconds(5));
        this.keeper.drain();
        assertThat(this.keeper.drained()).isDone();
        assertThat(this.keeper.drainDeadline()).contains(deadline);
    }

    @Test
    void takesSessionsAgainWhenItResumes() {
        assertThat(this.keeper.drainDeadline()).isEmpty();
        this.keeper.endDue();
        this.keeper.drain();
        this.keeper.resume();
        this.keeper.resume();
        assertThat(this.keeper.drained()).isNotDone();
        assertThat(this.keeper.drainDeadline()).isEmpty();
        assertThat(this.keeper.lease().refusal()).isEmpty();
        assertThat(this.keeper.rules().sessionLimit()).isEqualTo(2);
    }

    @Test
    void readsItsLimitAndTimeoutFromTheConfiguration() {
        final ProtocolSessionKeeperUseCase configured = new ProtocolSessionKeeperUseCase(7, Duration.ofSeconds(3),
                "postgresql", org.mockito.Mockito.mock(ProtocolSessionCounter.class));
        assertThat(configured.rules()).isEqualTo(new ProtocolSessions(7, Duration.ofSeconds(3)));
    }

    @Test
    void countsTheOpenSessionsTheRefusalsByReasonAndTheLoginsByKind() {
        final java.util.List<String> counted = new java.util.ArrayList<>();
        final java.util.concurrent.atomic.AtomicReference<java.util.function.IntSupplier> open =
                new java.util.concurrent.atomic.AtomicReference<>();
        final ProtocolSessionCounter recording = new ProtocolSessionCounter() {
            @Override
            public void watchOpen(final java.util.function.IntSupplier openSessions) {
                open.set(openSessions);
            }

            @Override
            public void refused(final String reason) {
                counted.add("refused " + reason);
            }

            @Override
            public void login(final String kind, final boolean accepted) {
                counted.add(kind + " " + accepted);
            }
        };
        final ProtocolSessionKeeperUseCase counting = new ProtocolSessionKeeperUseCase(
                new ProtocolSessions(1, Duration.ofSeconds(20)), this.clock, recording, true);
        counting.lease();
        counting.lease();
        assertThat(open.get().getAsInt()).isEqualTo(1);
        counting.drain();
        counting.lease();
        counting.loginEnded(io.github.skyglass.ddc.database.spi.LoginKind.TOKEN, true);
        counting.loginEnded(io.github.skyglass.ddc.database.spi.LoginKind.PASSWORD, false);
        new ProtocolSessionKeeperUseCase(new ProtocolSessions(1, Duration.ZERO), this.clock, recording, false)
                .loginEnded(io.github.skyglass.ddc.database.spi.LoginKind.TOKEN, false);
        assertThat(counted).containsExactly("refused limit", "refused drain", "client-secret true", "password false",
                "token false");
    }
}

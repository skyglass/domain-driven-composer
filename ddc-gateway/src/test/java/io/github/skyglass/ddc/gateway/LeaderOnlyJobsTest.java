package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;

/** The registrar connects each job's runner to the election: leadership, heartbeats, alerts, and transfers. */
class LeaderOnlyJobsTest {
    private final SimpleAsyncTaskScheduler scheduler = new SimpleAsyncTaskScheduler();
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final BackgroundJobs jobs = new BackgroundJobs(Clock.systemUTC(), registry);
    private final Election election = new Election();
    private final LeaderOnlyJobs leaderJobs = new LeaderOnlyJobs(
            new BackgroundWork(scheduler, new SimpleAsyncTaskExecutor(), jobs), election, Clock.systemUTC(), registry);

    @AfterEach
    void stop() {
        leaderJobs.close();
        scheduler.close();
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void runsOnlyWhileLeadingAndRecordsEachSuccessAsAHeartbeat() {
        final AtomicInteger runs = new AtomicInteger();
        leaderJobs.register(new LeaderJobSettings("sweep", Duration.ofMillis(10), Duration.ofSeconds(1)),
                runs::incrementAndGet);
        await().during(Duration.ofMillis(50)).atMost(Duration.ofSeconds(1)).until(() -> runs.get() == 0);
        assertThat(jobs.snapshot("sweep").orElseThrow().active()).isFalse();
        assertThat(jobs.snapshot("sweep").orElseThrow().overdue()).isFalse();
        election.lead(true);
        await().atMost(Duration.ofSeconds(1)).until(() -> election.lastSuccess("sweep").isPresent());
        assertThat(jobs.snapshot("sweep").orElseThrow().active()).isTrue();
        assertThat(jobs.snapshot("sweep").orElseThrow().kind()).isEqualTo(BackgroundJobs.Kind.LEADER);
        assertThat(leaderJobs.drain(Duration.ofSeconds(1))).isTrue();
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void transfersTheLeadershipAfterThreeLocalFailuresAndAlertsOnADependencysFailure() {
        election.lead(true);
        leaderJobs.register(new LeaderJobSettings("local", Duration.ofMillis(10), Duration.ofSeconds(1),
                Duration.ofSeconds(1)), () -> {
                    throw new IllegalStateException("broken here");
                });
        leaderJobs.register(new LeaderJobSettings("remote", Duration.ofMillis(10), Duration.ofSeconds(1)), () -> {
            throw new LeaderJobFailure(LeaderJobFailureScope.DEPENDENCY, "database down", null);
        });
        await().atMost(Duration.ofSeconds(2)).until(() -> election.transfers.get() == 1);
        await().atMost(Duration.ofSeconds(1)).until(() -> count("ddc.gateway.leader-job.dependency-failures", "remote") > 0);
        assertThat(count("ddc.gateway.leader-job.local-failures", "local")).isGreaterThanOrEqualTo(3);
        assertThat(count("ddc.gateway.leader-job.transfers", "local")).isEqualTo(1);
        assertThat(count("ddc.gateway.leader-job.transfers", "remote")).isZero();
        assertThat(jobs.snapshot("local").orElseThrow().lastFailureType()).contains(IllegalStateException.class.getName());
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void alertsWhenTheCommittedHeartbeatIsOverdueAndStopsAJobWhenItsRegistrationCloses() {
        election.successes.put("old", Instant.EPOCH);
        election.lead(true);
        final LeaderJobRegistration registration = leaderJobs.register(
                new LeaderJobSettings("old", Duration.ofMillis(10), Duration.ofMillis(1)), () -> {
                    throw new LeaderJobFailure(LeaderJobFailureScope.DEPENDENCY, "still down", null);
                });
        await().atMost(Duration.ofSeconds(1)).until(() -> count("ddc.gateway.leader-job.overdue", "old") > 0);
        registration.close();
        assertThat(jobs.snapshot("old")).isEmpty();
    }

    @Test
    void anInstanceWithoutAGroupLeadsAloneAndCannotTransfer() {
        final LeaderElection alone = LeaderElection.alone();
        final List<Boolean> seen = new ArrayList<>();
        alone.observeLeadership(seen::add);
        alone.recordSuccess("sweep", Instant.EPOCH);
        assertThat(seen).containsExactly(true);
        assertThat(alone.lastSuccess("sweep")).contains(Instant.EPOCH);
        assertThat(alone.transferLeadership()).isFalse();
        assertThat(alone.requestTimeout()).isPositive();
    }

    @Test
    void refusesSettingsThatAreNotPositive() {
        final Duration none = Duration.ZERO;
        final Duration minute = Duration.ofMinutes(1);
        assertThatThrownBy(() -> new LeaderJobSettings(" ", minute, minute)).hasMessageStartingWith("E-DDC-70");
        assertThatThrownBy(() -> new LeaderJobSettings("sweep", none, minute)).hasMessageStartingWith("E-DDC-70");
        assertThatThrownBy(() -> new LeaderJobSettings("sweep", minute, none)).hasMessageStartingWith("E-DDC-70");
        assertThatThrownBy(() -> new LeaderJobSettings("sweep", minute, minute, minute.negated()))
                .hasMessageStartingWith("E-DDC-70");
        assertThat(new LeaderJobSettings("sweep", minute, minute).runTimeout()).isZero();
    }

    private double count(final String name, final String job) {
        return Optional.ofNullable(registry.find(name).tag("job", job).counter()).map(Counter::count).orElse(0.0);
    }

    private static final class Election implements LeaderElection {
        private final List<Consumer<Boolean>> observers = new ArrayList<>();
        private final Map<String, Instant> successes = new ConcurrentHashMap<>();
        private final AtomicInteger transfers = new AtomicInteger();
        private boolean leader;

        void lead(final boolean leads) {
            this.leader = leads;
            observers.forEach(observer -> observer.accept(leads));
        }

        @Override
        public void observeLeadership(final Consumer<Boolean> observer) {
            observers.add(observer);
            observer.accept(leader);
        }

        @Override
        public void recordSuccess(final String kind, final Instant time) {
            successes.put(kind, time);
        }

        @Override
        public Optional<Instant> lastSuccess(final String kind) {
            return Optional.ofNullable(successes.get(kind));
        }

        @Override
        public boolean transferLeadership() {
            transfers.incrementAndGet();
            return false;
        }

        @Override
        public Duration requestTimeout() {
            return Duration.ofSeconds(1);
        }
    }
}

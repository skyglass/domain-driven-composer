package net.skycomposer.sgc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;

/** Leadership, timeout, and failure handling of the leader-only job runner. */
class LeaderOnlyJobRunnerTest {
    private final SimpleAsyncTaskScheduler scheduler = new SimpleAsyncTaskScheduler();
    private final BackgroundWork background = new BackgroundWork(scheduler, new SimpleAsyncTaskExecutor(),
            new BackgroundJobs(Clock.systemUTC(), new SimpleMeterRegistry()));

    @AfterEach
    void stopTheScheduler() {
        scheduler.close();
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void startsOnlyWhenLeaderAndStopsWhenLeadershipIsLost() {
        final AtomicInteger runs = new AtomicInteger();
        try (LeaderOnlyJobRunner runner = runner(runs::incrementAndGet, new Observer(), settings(1, Duration.ofMillis(100)))) {
            await().during(Duration.ofMillis(40)).atMost(Duration.ofSeconds(1)).until(() -> runs.get() == 0);
            runner.leadershipChanged(true);
            runner.leadershipChanged(true);
            await().atMost(Duration.ofSeconds(1)).until(() -> runs.get() > 0);
            runner.leadershipChanged(false);
            final int stoppedAt = runs.get();
            await().during(Duration.ofMillis(40)).atMost(Duration.ofSeconds(1)).until(() -> runs.get() == stoppedAt);
        }
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void cancelsAnOverdueRunAndStartsAnotherSlot() {
        final AtomicInteger runs = new AtomicInteger();
        final CountDownLatch interrupted = new CountDownLatch(1);
        final Observer observer = new Observer();
        try (LeaderOnlyJobRunner runner = runner(() -> {
            runs.incrementAndGet();
            LockSupport.parkNanos(Duration.ofSeconds(1).toNanos());
            if (Thread.interrupted()) {
                interrupted.countDown();
            }
        }, observer, settings(1, Duration.ofMillis(30)))) {
            runner.leadershipChanged(true);
            await().atMost(Duration.ofSeconds(1)).until(() -> observer.overdue.get() > 0);
            await().atMost(Duration.ofSeconds(1)).until(() -> interrupted.getCount() == 0);
            await().atMost(Duration.ofSeconds(1)).until(() -> runs.get() > 1);
        }
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void dependencyFailureAlertsWithoutRequestingATransfer() {
        final Observer observer = new Observer();
        observer.lastSuccess = Optional.of(Instant.EPOCH);
        try (LeaderOnlyJobRunner runner = runner(() -> {
            throw new LeaderJobFailure(LeaderJobFailureScope.DEPENDENCY, "down", null);
        }, observer, settings(1, Duration.ofMillis(100)))) {
            runner.leadershipChanged(true);
            await().atMost(Duration.ofSeconds(1)).until(() -> observer.dependencyFailures.get() > 0);
            assertThat(observer.transferRequests).hasValue(0);
            assertThat(observer.lastSuccess()).contains(Instant.EPOCH);
        }
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void repeatedLocalFailureRequestsOneTransferDuringThePause() {
        final Observer observer = new Observer();
        observer.lastSuccess = Optional.of(Instant.EPOCH);
        try (LeaderOnlyJobRunner runner = runner(() -> {
            throw new IllegalStateException("local");
        }, observer, new LeaderOnlyJobRunner.Settings(Duration.ofMillis(10), Duration.ofMillis(100),
                Duration.ofSeconds(1), 2, Duration.ofSeconds(1)))) {
            runner.leadershipChanged(true);
            await().atMost(Duration.ofSeconds(1)).until(() -> observer.transferRequests.get() == 1);
            await().during(Duration.ofMillis(80)).atMost(Duration.ofSeconds(1))
                    .until(() -> observer.transferRequests.get() == 1);
            assertThat(observer.lastSuccess()).contains(Instant.EPOCH);
        }
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void alertsOnceWhenTheDurableHeartbeatIsOverdue() {
        final Observer observer = new Observer();
        observer.lastSuccess = Optional.of(Instant.EPOCH);
        final var settings = new LeaderOnlyJobRunner.Settings(Duration.ofMillis(10), Duration.ofMillis(100),
                Duration.ofSeconds(1), 2, Duration.ofSeconds(1));
        try (LeaderOnlyJobRunner runner = new LeaderOnlyJobRunner(background,
                Clock.fixed(Instant.EPOCH.plusSeconds(2), ZoneOffset.UTC), settings, () -> {
                }, observer)) {
            runner.leadershipChanged(true);
            await().atMost(Duration.ofSeconds(1)).until(() -> observer.overdue.get() == 1);
            await().during(Duration.ofMillis(40)).atMost(Duration.ofSeconds(1)).until(() -> observer.overdue.get() == 1);
        }
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void timeoutDoesNotAdvanceTheDurableHeartbeat() {
        final Observer observer = new Observer();
        observer.lastSuccess = Optional.of(Instant.EPOCH);
        try (LeaderOnlyJobRunner runner = runner(() -> LockSupport.parkNanos(Duration.ofSeconds(1).toNanos()), observer,
                settings(1, Duration.ofMillis(30)))) {
            runner.leadershipChanged(true);
            await().atMost(Duration.ofSeconds(1)).until(() -> observer.overdue.get() > 0);
            assertThat(observer.lastSuccess()).contains(Instant.EPOCH);
        }
    }

    // [utest -> dsn~one-scheduler-one-executor~1]
    @Test
    void drainLetsTheActiveRunFinishAndStartsNoNewRun() throws Exception {
        final CountDownLatch running = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicInteger runs = new AtomicInteger();
        final AtomicBoolean finished = new AtomicBoolean();
        try (LeaderOnlyJobRunner runner = runner(() -> {
            runs.incrementAndGet();
            running.countDown();
            try {
                release.await();
            } catch (final InterruptedException _) {
                Thread.currentThread().interrupt();
                return;
            }
            finished.set(true);
        }, new Observer(), settings(3, Duration.ofSeconds(10)))) {
            runner.leadershipChanged(true);
            assertThat(running.await(5, TimeUnit.SECONDS)).isTrue();
            scheduler.schedule(release::countDown, Instant.now().plusMillis(50));
            final boolean drained = runner.drain(Duration.ofSeconds(5));
            await().during(Duration.ofMillis(100)).atMost(Duration.ofSeconds(1)).until(() -> runs.get() == 1);
            assertThat(drained).isTrue();
            assertThat(finished).as("the active run finished").isTrue();
        }
    }

    // [utest -> dsn~one-scheduler-one-executor~1]
    @Test
    void drainCancelsARunPastTheWaitAndEndsAtOnceWithoutARun() throws Exception {
        final CountDownLatch running = new CountDownLatch(1);
        final AtomicBoolean interrupted = new AtomicBoolean();
        try (LeaderOnlyJobRunner slow = runner(() -> {
            running.countDown();
            try {
                new CountDownLatch(1).await();
            } catch (final InterruptedException _) {
                interrupted.set(true);
                Thread.currentThread().interrupt();
            }
        }, new Observer(), settings(3, Duration.ofSeconds(30)));
                LeaderOnlyJobRunner idle = runner(() -> {
                }, new Observer(), settings(3, Duration.ofSeconds(30)))) {
            slow.leadershipChanged(true);
            assertThat(running.await(5, TimeUnit.SECONDS)).isTrue();
            final boolean drained = slow.drain(Duration.ofMillis(50));
            await().atMost(Duration.ofSeconds(5)).untilTrue(interrupted);
            assertThat(drained).isFalse();
            assertThat(idle.drain(Duration.ofMillis(50))).isTrue();
        }
    }

    @Test
    void drainTreatsAFailedRunAsEnded() throws Exception {
        final CountDownLatch started = new CountDownLatch(1);
        try (LeaderOnlyJobRunner failing = runner(() -> {
            started.countDown();
            throw new IllegalStateException("failed");
        }, new Observer(), settings(3, Duration.ofSeconds(30)))) {
            failing.leadershipChanged(true);
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(failing.drain(Duration.ofSeconds(1))).isTrue();
        }
    }

    @ParameterizedTest
    @CsvSource({ "0,1000,1000,1,0", "-1,1000,1000,1,0", "10,0,1000,1,0", "10,-1,1000,1,0", "10,1000,0,1,0",
            "10,1000,-1,1,0", "10,1000,1000,1,-1", "10,1000,1000,0,0" })
    void refusesSettingsThatAreNotPositive(final long interval, final long timeout, final long overdueLimit,
            final int failureLimit, final long pause) {
        final Duration intervalDuration = Duration.ofMillis(interval);
        final Duration timeoutDuration = Duration.ofMillis(timeout);
        final Duration overdueDuration = Duration.ofMillis(overdueLimit);
        final Duration pauseDuration = Duration.ofMillis(pause);
        assertThatThrownBy(() -> new LeaderOnlyJobRunner.Settings(intervalDuration, timeoutDuration, overdueDuration,
                failureLimit, pauseDuration)).isInstanceOf(IllegalArgumentException.class).hasMessageStartingWith("E-SGC-71");
    }

    // [utest -> dsn~wake-the-apply-by-an-in-memory-commit-signal~1]
    @Test
    void aWakeRunsTheJobBeforeItsPeriodOnTheLeaderOnlyAndCoalesces() {
        final AtomicInteger runs = new AtomicInteger();
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicBoolean hold = new AtomicBoolean();
        final LeaderOnlyJobRunner.Settings hourly = new LeaderOnlyJobRunner.Settings(Duration.ofHours(1),
                Duration.ofMinutes(1), Duration.ofHours(2), 1, Duration.ofSeconds(1));
        try (LeaderOnlyJobRunner runner = runner(() -> {
            runs.incrementAndGet();
            if (hold.get()) {
                try {
                    release.await();
                } catch (final InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }, new Observer(), hourly)) {
            runner.wake(Duration.ZERO);
            await().during(Duration.ofMillis(50)).atMost(Duration.ofSeconds(1)).until(() -> runs.get() == 0);
            runner.leadershipChanged(true);
            await().atMost(Duration.ofSeconds(1)).until(() -> runs.get() == 1);

            hold.set(true);
            runner.wake(Duration.ZERO);
            await().atMost(Duration.ofSeconds(1)).until(() -> runs.get() == 2);
            hold.set(false);
            runner.wake(Duration.ZERO);
            runner.wake(Duration.ZERO);
            release.countDown();
            await().atMost(Duration.ofSeconds(1)).until(() -> runs.get() == 3);
            await().during(Duration.ofMillis(100)).atMost(Duration.ofSeconds(1)).until(() -> runs.get() == 3);

            runner.wake(Duration.ofMillis(20));
            runner.wake(Duration.ofMillis(20));
            await().atMost(Duration.ofSeconds(1)).until(() -> runs.get() == 4);
            await().during(Duration.ofMillis(100)).atMost(Duration.ofSeconds(1)).until(() -> runs.get() == 4);
        }
    }

    private LeaderOnlyJobRunner runner(final LeaderJob job, final Observer observer,
            final LeaderOnlyJobRunner.Settings settings) {
        return new LeaderOnlyJobRunner(background, Clock.systemUTC(), settings, job, observer);
    }

    private static LeaderOnlyJobRunner.Settings settings(final int localFailureLimit, final Duration timeout) {
        return new LeaderOnlyJobRunner.Settings(Duration.ofMillis(10), timeout, Duration.ofSeconds(1), localFailureLimit,
                Duration.ofSeconds(1));
    }

    private static final class Observer implements LeaderOnlyJobRunner.Observer {
        private final AtomicInteger overdue = new AtomicInteger();
        private final AtomicInteger dependencyFailures = new AtomicInteger();
        private final AtomicInteger transferRequests = new AtomicInteger();
        private volatile Optional<Instant> lastSuccess = Optional.empty();

        @Override
        public void succeeded(final Instant time) {
            this.lastSuccess = Optional.of(time);
        }

        @Override
        public Optional<Instant> lastSuccess() {
            return this.lastSuccess;
        }

        @Override
        public void overdue() {
            this.overdue.incrementAndGet();
        }

        @Override
        public void dependencyFailed(final Exception failure) {
            this.dependencyFailures.incrementAndGet();
        }

        @Override
        public void localFailed(final Exception failure) {
            // Transfer is asserted separately.
        }

        @Override
        public void transferRequested() {
            this.transferRequests.incrementAndGet();
        }
    }
}

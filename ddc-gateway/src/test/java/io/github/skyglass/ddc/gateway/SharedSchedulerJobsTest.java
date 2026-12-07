package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicInteger;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.scheduling.TaskScheduler;

class SharedSchedulerJobsTest {
    private static final Instant START = Instant.parse("2026-12-07T12:00:00Z");
    private final MutableClock clock = new MutableClock(START);
    private final TaskScheduler scheduler = mock(TaskScheduler.class);
    private final ScheduledFuture<?> future = mock(ScheduledFuture.class);
    private final BackgroundJobs jobs = new BackgroundJobs(clock, new SimpleMeterRegistry());
    private final SharedSchedulerJobs registrars = new SharedSchedulerJobs(
            new BackgroundWork(scheduler, mock(Executor.class), jobs));

    SharedSchedulerJobsTest() {
        when(scheduler.getClock()).thenReturn(clock);
        when(scheduler.scheduleWithFixedDelay(any(Runnable.class), any(Instant.class), any(Duration.class)))
                .thenAnswer(invocation -> future);
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void runsAnInstanceJobOnTheSharedSchedulerAtItsInterval() {
        final AtomicInteger runs = new AtomicInteger();
        registrars.register("cache-refresh", Duration.ofSeconds(30), Duration.ofMinutes(2), runs::incrementAndGet);
        runScheduled(Duration.ofSeconds(30));
        assertThat(runs).hasValue(1);
        assertThat(jobs.snapshot("cache-refresh").orElseThrow().kind()).isEqualTo(BackgroundJobs.Kind.INSTANCE);
        assertThat(jobs.snapshot("cache-refresh").orElseThrow().lastSuccess()).contains(START);
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void recordsAFailedRunOfALeaderJobAndRunsItAgain() {
        final AtomicInteger runs = new AtomicInteger();
        registrars.register(new LeaderJobSettings("purge", Duration.ofHours(1), Duration.ofHours(3), () -> {
            if (runs.incrementAndGet() == 1) {
                throw new IllegalStateException("the first run fails");
            }
        }));
        final Runnable run = runScheduled(Duration.ofHours(1));
        run.run();
        final BackgroundJobs.Snapshot snapshot = jobs.snapshot("purge").orElseThrow();
        assertThat(runs).hasValue(2);
        assertThat(snapshot.kind()).isEqualTo(BackgroundJobs.Kind.LEADER);
        assertThat(snapshot.lastFailureType()).contains(IllegalStateException.class.getName());
        assertThat(snapshot.lastSuccess()).isPresent();
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void stopsAJobWhenItsRegistrationCloses() throws Exception {
        registrars.register("cache-refresh", Duration.ofSeconds(30), Duration.ofMinutes(2), () -> {
        }).close();
        verify(future).cancel(false);
        assertThat(jobs.snapshot()).isEmpty();
    }

    private Runnable runScheduled(final Duration interval) {
        final ArgumentCaptor<Runnable> run = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).scheduleWithFixedDelay(run.capture(), eq(START), eq(interval));
        run.getValue().run();
        return run.getValue();
    }
}

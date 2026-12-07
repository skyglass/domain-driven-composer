package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Status;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;

class BackgroundJobsMonitoringConfigurationTest {
    private static final Instant START = Instant.parse("2026-12-07T12:00:00Z");
    private final MutableClock clock = new MutableClock(START);
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final BackgroundJobs jobs = new BackgroundJobs(clock, registry);
    private final SimpleAsyncTaskScheduler scheduler = mock(SimpleAsyncTaskScheduler.class);
    private final SimpleAsyncTaskExecutor executor = mock(SimpleAsyncTaskExecutor.class);

    BackgroundJobsMonitoringConfigurationTest() {
        when(scheduler.isRunning()).thenReturn(true);
        when(executor.isActive()).thenReturn(true);
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void keepsLivenessUpWhileTheSchedulerTicks() {
        heartbeat().succeeded();
        assertThat(BackgroundJobsMonitoringConfiguration.backgroundWorkHealth(jobs, scheduler, executor).getStatus())
                .isEqualTo(Status.UP);
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void turnsLivenessDownWhenTheSchedulerStopsTicking() {
        heartbeat().succeeded();
        clock.advance(Duration.ofSeconds(16));
        assertThat(BackgroundJobsMonitoringConfiguration.backgroundWorkHealth(jobs, scheduler, executor).getStatus())
                .isEqualTo(Status.DOWN);
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void turnsLivenessDownWhenTheExecutorStopped() {
        when(executor.isActive()).thenReturn(false);
        assertThat(BackgroundJobsMonitoringConfiguration.backgroundWorkHealth(jobs, scheduler, executor).getStatus())
                .isEqualTo(Status.DOWN);
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void reportsAnOverdueJobInReadinessWhileLivenessStaysUp() {
        heartbeat();
        jobs.register("record-purge", BackgroundJobs.Kind.LEADER, Duration.ofHours(1), Duration.ofHours(3));
        clock.advance(Duration.ofHours(4));
        jobs.snapshot(BackgroundJobsMonitoringConfiguration.HEARTBEAT).orElseThrow();
        final var configuration = new BackgroundJobsMonitoringConfiguration();
        assertThat(configuration.backgroundJobsHealthIndicator(jobs).health(true).getDetails())
                .containsEntry("overdue", java.util.List.of("record-purge", "scheduler-heartbeat"));
        assertThat(registry.get("ddc.gateway.job.overdue").tag("job", "record-purge").gauge().value()).isEqualTo(1);
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void listsEveryJobForOperators() {
        final BackgroundJobs.Job heartbeat = heartbeat();
        heartbeat.started();
        heartbeat.succeeded();
        assertThat(new BackgroundJobsMonitoringConfiguration().jobsEndpoint(jobs).jobs()).singleElement()
                .satisfies(job -> {
                    assertThat(job.name()).isEqualTo("scheduler-heartbeat");
                    assertThat(job.kind()).isEqualTo("INSTANCE");
                    assertThat(job.interval()).isEqualTo("PT5S");
                    assertThat(job.lastSuccess()).isEqualTo(START.toString());
                    assertThat(job.lastFailure()).isNull();
                });
        assertThat(BackgroundJobsMonitoringConfiguration.age(jobs)).isNotNaN();
    }

    @Test
    void measuresNoHeartbeatAgeBeforeTheFirstTick() {
        assertThat(BackgroundJobsMonitoringConfiguration.age(jobs)).isNaN();
        assertThat(new BackgroundJobsMonitoringConfiguration().schedulerHeartbeatAge(jobs, registry).getId().getName())
                .isEqualTo("ddc.gateway.scheduler.heartbeat.age");
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void registersTheHeartbeatAsAnInstanceJobThatMayMissItsBeats() throws Exception {
        final var registrar = new SharedSchedulerJobs(new BackgroundWork(scheduler, executor, jobs));
        when(scheduler.getClock()).thenReturn(clock);
        when(scheduler.scheduleWithFixedDelay(org.mockito.ArgumentMatchers.any(Runnable.class),
                org.mockito.ArgumentMatchers.any(Instant.class), org.mockito.ArgumentMatchers.any(Duration.class)))
                .thenAnswer(invocation -> mock(java.util.concurrent.ScheduledFuture.class));
        final AutoCloseable heartbeat = new BackgroundJobsMonitoringConfiguration().schedulerHeartbeat(registrar,
                Duration.ofSeconds(5), 3);
        assertThat(jobs.snapshot(BackgroundJobsMonitoringConfiguration.HEARTBEAT)).hasValueSatisfying(job -> {
            assertThat(job.kind()).isEqualTo(BackgroundJobs.Kind.INSTANCE);
            assertThat(job.overdueLimit()).isEqualTo(Duration.ofSeconds(15));
        });
        heartbeat.close();
        assertThat(jobs.snapshot()).isEmpty();
    }

    // [utest -> dsn~background-jobs-through-registrars~1]
    @Test
    void probesTheBackgroundWorkThroughItsHealthIndicator() {
        heartbeat().succeeded();
        assertThat(new BackgroundJobsMonitoringConfiguration()
                .backgroundWorkHealthIndicator(jobs, scheduler, executor).health(true).getDetails())
                .containsEntry("schedulerRunning", true).containsEntry("executorActive", true)
                .containsEntry("lastHeartbeat", START.toString());
    }

    private BackgroundJobs.Job heartbeat() {
        return jobs.register(BackgroundJobsMonitoringConfiguration.HEARTBEAT, BackgroundJobs.Kind.INSTANCE,
                Duration.ofSeconds(5), Duration.ofSeconds(15));
    }
}

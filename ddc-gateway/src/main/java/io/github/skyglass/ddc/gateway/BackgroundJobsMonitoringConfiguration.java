package io.github.skyglass.ddc.gateway;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.Lifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.TaskScheduler;

/**
 * The watchdog of the background work and its view for operators (ADR-158), on no thread of its own: a heartbeat job
 * proves that the scheduler ticks, and the health indicators read the registry when they are probed. A scheduler that
 * stopped ticking, or a stopped scheduler or executor, makes liveness DOWN, so the orchestrator restarts the instance; a
 * failing dependency never touches liveness. An overdue job shows in readiness's details and in
 * {@code ddc.gateway.job.overdue}; {@code /actuator/jobs} lists every job.
 */
@Configuration(proxyBeanMethods = false)
public class BackgroundJobsMonitoringConfiguration {
    /** The name of the scheduler's heartbeat job. */
    public static final String HEARTBEAT = "scheduler-heartbeat";

    /**
     * @param registrar the registrar of jobs of every instance
     * @param interval how often the scheduler proves that it ticks
     * @param misses how many intervals without a tick make liveness DOWN
     * @return the heartbeat job, closed with the application
     */
    // [impl -> dsn~background-jobs-through-registrars~1]
    @Bean(destroyMethod = "close")
    public AutoCloseable schedulerHeartbeat(final InstanceJobRegistrar registrar,
            @Value("${ddc.gateway.background.heartbeat-interval}") final Duration interval,
            @Value("${ddc.gateway.background.heartbeat-misses}") final int misses) {
        return registrar.register(HEARTBEAT, interval, interval.multipliedBy(misses), () -> {
            // The run itself is the proof: the scheduler started it.
        });
    }

    /**
     * @param jobs the registry of jobs
     * @param scheduler the shared scheduler
     * @param executor the shared executor
     * @return health indicator {@code backgroundWork}, part of liveness
     */
    // [impl -> dsn~background-jobs-through-registrars~1]
    @Bean
    public HealthIndicator backgroundWorkHealthIndicator(final BackgroundJobs jobs,
            @Qualifier("taskScheduler") final TaskScheduler scheduler,
            @Qualifier("applicationTaskExecutor") final SimpleAsyncTaskExecutor executor) {
        return () -> backgroundWorkHealth(jobs, scheduler, executor);
    }

    static Health backgroundWorkHealth(final BackgroundJobs jobs, final TaskScheduler scheduler,
            final SimpleAsyncTaskExecutor executor) {
        final Optional<BackgroundJobs.Snapshot> heartbeat = jobs.snapshot(HEARTBEAT);
        final boolean schedulerRunning = !(scheduler instanceof final Lifecycle lifecycle) || lifecycle.isRunning();
        final boolean stopped = !schedulerRunning || !executor.isActive();
        final boolean silent = heartbeat.map(BackgroundJobs.Snapshot::overdue).orElse(false);
        final Health.Builder health = stopped || silent ? Health.down() : Health.up();
        heartbeat.flatMap(BackgroundJobs.Snapshot::lastSuccess)
                .ifPresent(tick -> health.withDetail("lastHeartbeat", tick.toString()));
        return health.withDetail("schedulerRunning", schedulerRunning).withDetail("executorActive", executor.isActive())
                .build();
    }

    /**
     * @param jobs the registry of jobs
     * @return health indicator {@code backgroundJobs}, part of readiness: UP, with the overdue jobs in its details, so
     *         an overdue job alerts without taking the instance out of traffic
     */
    // [impl -> dsn~background-jobs-through-registrars~1]
    @Bean
    public HealthIndicator backgroundJobsHealthIndicator(final BackgroundJobs jobs) {
        return () -> Health.up().withDetail("overdue", overdueJobs(jobs)).build();
    }

    static List<String> overdueJobs(final BackgroundJobs jobs) {
        return jobs.snapshot().stream().filter(BackgroundJobs.Snapshot::overdue).map(BackgroundJobs.Snapshot::name)
                .toList();
    }

    /**
     * @param jobs the registry of jobs
     * @param registry where the metric is registered
     * @return the gauge {@code ddc.gateway.scheduler.heartbeat.age}, in seconds since the scheduler's last tick
     */
    @Bean
    public Gauge schedulerHeartbeatAge(final BackgroundJobs jobs, final MeterRegistry registry) {
        return Gauge.builder("ddc.gateway.scheduler.heartbeat.age", jobs, BackgroundJobsMonitoringConfiguration::age)
                .description("Seconds since the shared scheduler last proved that it ticks").baseUnit("seconds")
                .register(registry);
    }

    static double age(final BackgroundJobs jobs) {
        return jobs.snapshot(HEARTBEAT).flatMap(BackgroundJobs.Snapshot::lastSuccess)
                .map(tick -> Duration.between(tick, Instant.now()).toMillis() / 1000.0).orElse(Double.NaN);
    }

    /**
     * @param jobs the registry of jobs
     * @return the endpoint {@code /actuator/jobs}, for operators
     */
    @Bean
    public JobsEndpoint jobsEndpoint(final BackgroundJobs jobs) {
        return new JobsEndpoint(jobs);
    }

    /**
     * {@code /actuator/jobs}: every periodic job of this instance with its interval, last start, success, and failure,
     * next due time, and whether it is overdue. A failure shows its type and time, never its message (ADR-136).
     */
    @Endpoint(id = "jobs")
    public static final class JobsEndpoint {
        private final BackgroundJobs jobs;

        JobsEndpoint(final BackgroundJobs jobs) {
            this.jobs = jobs;
        }

        /**
         * One job as an operator sees it.
         *
         * @param name the job's name
         * @param kind {@code LEADER} or {@code INSTANCE}
         * @param interval how often it runs, as an ISO-8601 duration
         * @param overdueLimit how long after its last success it counts as overdue
         * @param active whether it runs on this instance now; a leader job runs only on the leader
         * @param lastStart its last start, or {@code null}
         * @param lastSuccess its last success, or {@code null}
         * @param lastFailure its last failure, or {@code null}
         * @param lastFailureType the exception type of its last failure, or {@code null}
         * @param nextDue when it runs next
         * @param overdue whether it is active and has not succeeded within its overdue limit
         */
        public record Job(String name, String kind, String interval, String overdueLimit, boolean active, String lastStart,
                String lastSuccess, String lastFailure, String lastFailureType, String nextDue, boolean overdue) {
        }

        /** @return every job of this instance, by name */
        // [impl -> dsn~background-jobs-through-registrars~1]
        @ReadOperation
        public List<Job> jobs() {
            return jobs.snapshot().stream()
                    .map(job -> new Job(job.name(), job.kind().name(), job.interval().toString(),
                            job.overdueLimit().toString(), job.active(), text(job.lastStart()), text(job.lastSuccess()),
                            text(job.lastFailure()), job.lastFailureType().orElse(null), job.nextDue().toString(),
                            job.overdue()))
                    .toList();
        }

        private static String text(final Optional<Instant> time) {
            return time.map(Instant::toString).orElse(null);
        }
    }
}

package net.skycomposer.sgc.gateway;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.concurrent.ConcurrentHashMap;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * Every periodic job of this instance and how it went (ADR-158): its last start, success, and failure, when it is due,
 * and whether it is overdue. The jobs report to it themselves; the health indicators, the metrics
 * {@code sgc.gateway.job.*}, and {@code /actuator/jobs} read it. It holds no thread and decides nothing.
 */
public final class BackgroundJobs {
    private final Clock clock;
    private final MeterRegistry registry;
    private final Map<String, Job> jobs = new ConcurrentHashMap<>();

    /** Where a job runs. */
    public enum Kind {
        /** Once across the installation. */
        LEADER,
        /** On every instance. */
        INSTANCE
    }

    /**
     * How one job went.
     *
     * @param name the job's name
     * @param kind where it runs
     * @param interval how often it runs
     * @param overdueLimit how long after its last success, or its registration, it counts as overdue
     * @param lastStart its last start on this instance
     * @param lastSuccess its last success on this instance
     * @param lastFailure its last failure on this instance
     * @param lastFailureType the exception type of its last failure; never its message, which may hold a credential
     *        (ADR-136)
     * @param nextDue when it runs next
     * @param overdue whether it has not succeeded within its overdue limit
     */
    public record Snapshot(String name, Kind kind, Duration interval, Duration overdueLimit, boolean active,
            Optional<Instant> lastStart,
            Optional<Instant> lastSuccess, Optional<Instant> lastFailure, Optional<String> lastFailureType,
            Instant nextDue, boolean overdue) {
    }

    /**
     * @param clock the time of the reports
     * @param registry where each job's metrics are registered
     */
    public BackgroundJobs(final Clock clock, final MeterRegistry registry) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.registry = Objects.requireNonNull(registry, "registry must not be null");
    }

    /**
     * @param name the job's name, unique on this instance
     * @param kind where it runs
     * @param interval how often it runs
     * @param overdueLimit how long after its last success it counts as overdue
     * @return the job, to which its runs report
     */
    // [impl -> dsn~background-jobs-through-registrars~1]
    public Job register(final String name, final Kind kind, final Duration interval, final Duration overdueLimit) {
        return register(name, kind, interval, overdueLimit, () -> true);
    }

    /**
     * @param name         the job's name, unique in the installation
     * @param kind         where it runs
     * @param interval     the wait between two runs
     * @param overdueLimit how long after its last success, or its registration, it counts as overdue
     * @param active       whether it runs on this instance now; a leader job runs only on the leader
     * @return the job, which its runs report to
     */
    public Job register(final String name, final Kind kind, final Duration interval, final Duration overdueLimit,
            final BooleanSupplier active) {
        final Job job = new Job(name, kind, interval, overdueLimit, active, clock.instant());
        jobs.put(name, job);
        Gauge.builder("sgc.gateway.job.overdue", job, current -> current.snapshot().overdue() ? 1 : 0)
                .description("Whether a periodic job is active and has not succeeded within its overdue limit").tag("job", name)
                .register(registry);
        return job;
    }

    /** @return every job, by name */
    public List<Snapshot> snapshot() {
        return jobs.values().stream().map(Job::snapshot).sorted(Comparator.comparing(Snapshot::name)).toList();
    }

    /**
     * @param name a job's name
     * @return how it went, empty when no job has the name
     */
    public Optional<Snapshot> snapshot(final String name) {
        return Optional.ofNullable(jobs.get(name)).map(Job::snapshot);
    }

    /** One job; its runs report their start, success, and failure. */
    public final class Job {
        private final String name;
        private final Kind kind;
        private final Duration interval;
        private final Duration overdueLimit;
        private final Instant registered;
        private final BooleanSupplier active;
        private final Counter runs;
        private final Counter failures;
        private volatile Instant lastStart;
        private volatile Instant lastSuccess;
        private volatile Instant lastFailure;
        private volatile String lastFailureType;

        private Job(final String name, final Kind kind, final Duration interval, final Duration overdueLimit,
                final BooleanSupplier active, final Instant registered) {
            this.active = Objects.requireNonNull(active, "active must not be null");
            this.name = Objects.requireNonNull(name, "name must not be null");
            this.kind = Objects.requireNonNull(kind, "kind must not be null");
            this.interval = Objects.requireNonNull(interval, "interval must not be null");
            this.overdueLimit = Objects.requireNonNull(overdueLimit, "overdueLimit must not be null");
            this.registered = registered;
            this.runs = Counter.builder("sgc.gateway.job.runs").description("Runs of a periodic job").tag("job", name)
                    .register(registry);
            this.failures = Counter.builder("sgc.gateway.job.failures").description("Failed runs of a periodic job")
                    .tag("job", name).register(registry);
        }

        /** A run started. */
        public void started() {
            lastStart = clock.instant();
            runs.increment();
        }

        /** A run succeeded. */
        public void succeeded() {
            lastSuccess = clock.instant();
        }

        /** @param failure why a run failed; only its type is kept */
        public void failed(final Throwable failure) {
            lastFailure = clock.instant();
            lastFailureType = failure.getClass().getName();
            failures.increment();
        }

        /** The job ended: it is no longer listed. */
        public void close() {
            if (jobs.remove(name, this)) {
                registry.find("sgc.gateway.job.overdue").tag("job", name).meters().forEach(registry::remove);
            }
        }

        Snapshot snapshot() {
            final boolean running = active.getAsBoolean();
            final Instant since = lastSuccess == null ? registered : lastSuccess;
            final Instant base = lastStart == null ? registered : lastStart;
            return new Snapshot(name, kind, interval, overdueLimit, running, Optional.ofNullable(lastStart),
                    Optional.ofNullable(lastSuccess), Optional.ofNullable(lastFailure),
                    Optional.ofNullable(lastFailureType), base.plus(interval),
                    running && clock.instant().isAfter(since.plus(overdueLimit)));
        }
    }
}

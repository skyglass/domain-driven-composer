package net.skycomposer.sgc.gateway;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import net.skycomposer.sgc.errors.ErrorMessage;

/**
 * The registrar of leader jobs (ADR-158, ADR-196): each job gets a {@link LeaderOnlyJobRunner} on the shared scheduler,
 * started and stopped by the election's leadership notification; its successes are committed heartbeats, a run past
 * its timeout is cancelled and restarted, a dependency's failure only alerts, and three local failures in a row
 * transfer the leadership to a healthy peer, at most once a minute.
 */
public final class LeaderOnlyJobs implements LeaderJobRegistrar, AutoCloseable {
    private static final Logger LOG = System.getLogger(LeaderOnlyJobs.class.getName());
    private static final int LOCAL_FAILURE_LIMIT = 3;
    private static final Duration TRANSFER_PAUSE = Duration.ofMinutes(1);
    private final BackgroundWork background;
    private final LeaderElection election;
    private final Clock clock;
    private final MeterRegistry registry;
    private final List<LeaderOnlyJobRunner> runners = new CopyOnWriteArrayList<>();
    private volatile boolean leader;

    /**
     * @param background the shared scheduler, executor, and registry of jobs
     * @param election   the instance group's leadership
     * @param clock      the time runs are measured with
     * @param registry   where the jobs' alerts are counted
     */
    public LeaderOnlyJobs(final BackgroundWork background, final LeaderElection election, final Clock clock,
            final MeterRegistry registry) {
        this.background = Objects.requireNonNull(background, "background must not be null");
        this.election = Objects.requireNonNull(election, "election must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.registry = Objects.requireNonNull(registry, "registry must not be null");
        election.observeLeadership(this::leadershipChanged);
    }

    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    @Override
    public synchronized LeaderJobRegistration register(final LeaderJobSettings settings, final LeaderJob job) {
        final BackgroundJobs.Job reported = background.jobs().register(settings.kind(), BackgroundJobs.Kind.LEADER,
                settings.interval(), settings.overdueLimit(), () -> this.leader);
        final LeaderOnlyJobRunner runner = new LeaderOnlyJobRunner(background, clock,
                new LeaderOnlyJobRunner.Settings(settings.interval(),
                        settings.runTimeout().isZero() ? election.requestTimeout() : settings.runTimeout(),
                        settings.overdueLimit(), LOCAL_FAILURE_LIMIT, TRANSFER_PAUSE),
                () -> run(job, reported), new Alerts(settings.kind()));
        runners.add(runner);
        runner.leadershipChanged(this.leader);
        return new LeaderJobRegistration() {
            @Override
            public void close() {
                reported.close();
                runners.remove(runner);
                runner.close();
            }

            @Override
            public void wake(final Duration delay) {
                runner.wake(delay);
            }
        };
    }

    private static void run(final LeaderJob job, final BackgroundJobs.Job reported) throws LeaderJobFailure {
        reported.started();
        try {
            job.run();
            reported.succeeded();
        } catch (final LeaderJobFailure | RuntimeException failure) {
            reported.failed(failure);
            throw failure;
        }
    }

    private synchronized void leadershipChanged(final boolean leads) {
        this.leader = leads;
        runners.forEach(runner -> runner.leadershipChanged(leads));
    }

    /**
     * Lets every running job finish within the wait, and starts none after (ADR-55).
     *
     * @param wait how long the running jobs may still take
     * @return whether every job ended within the wait
     */
    public boolean drain(final Duration wait) {
        boolean drained = true;
        for (final LeaderOnlyJobRunner runner : runners) {
            drained &= runner.drain(wait);
        }
        return drained;
    }

    @Override
    public void close() {
        runners.forEach(LeaderOnlyJobRunner::close);
        runners.clear();
    }

    /** The alerts of one job: a log warning with its code and a counter each. */
    private final class Alerts implements LeaderOnlyJobRunner.Observer {
        private final String kind;
        private final Counter overdue;
        private final Counter dependencyFailures;
        private final Counter localFailures;
        private final Counter transfers;

        Alerts(final String kind) {
            this.kind = kind;
            this.overdue = counter("sgc.gateway.leader-job.overdue", "Runs of a leader job past a time limit");
            this.dependencyFailures = counter("sgc.gateway.leader-job.dependency-failures",
                    "Runs of a leader job that failed because a dependency was unavailable");
            this.localFailures = counter("sgc.gateway.leader-job.local-failures",
                    "Runs of a leader job that failed on this instance");
            this.transfers = counter("sgc.gateway.leader-job.transfers",
                    "Requests of a leader job to transfer the leadership to a healthy peer");
        }

        private Counter counter(final String name, final String description) {
            return Counter.builder(name).description(description).tag("job", kind).register(registry);
        }

        @Override
        public void succeeded(final Instant time) {
            election.recordSuccess(kind, time);
        }

        @Override
        public Optional<Instant> lastSuccess() {
            return election.lastSuccess(kind);
        }

        @Override
        public void overdue() {
            overdue.increment();
            LOG.log(Level.WARNING, () -> ErrorMessage.warning("W-SGC-66")
                    .message("The leader job {{job}} is overdue: a run exceeded its time limit, or it has not "
                            + "succeeded within its overdue limit.", kind)
                    .mitigation("See the job's last failure in /actuator/jobs and its own log entries.").toString());
        }

        @Override
        public void dependencyFailed(final Exception failure) {
            dependencyFailures.increment();
            LOG.log(Level.WARNING, () -> ErrorMessage.warning("W-SGC-67")
                    .message("A dependency of the leader job {{job}} failed: {{cause}}.", kind, failure.getMessage())
                    .mitigation("Make the dependency available; the leadership stays, because every instance sees "
                            + "the same outage.")
                    .toString());
        }

        @Override
        public void localFailed(final Exception failure) {
            localFailures.increment();
            LOG.log(Level.WARNING, () -> ErrorMessage.warning("W-SGC-68")
                    .message("The leader job {{job}} failed on this instance: {{cause}}.", kind, failure.getMessage())
                    .mitigation("See the job's own log entries; repeated local failures move the leadership to a "
                            + "healthy peer.")
                    .toString());
        }

        @Override
        public void transferRequested() {
            transfers.increment();
            if (!election.transferLeadership()) {
                LOG.log(Level.WARNING, () -> ErrorMessage.warning("W-SGC-69")
                        .message("The leader job {{job}} failed repeatedly; no healthy peer can take over.", kind)
                        .mitigation("Start another instance of the instance group, or restart this one.").toString());
            }
        }
    }
}

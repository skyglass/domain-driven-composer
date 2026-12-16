package net.skycomposer.sgc.gateway;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.scheduling.TaskScheduler;

import net.skycomposer.sgc.errors.ErrorMessage;

/**
 * Runs one job only while this instance leads the instance group (ADR-196). The election calls
 * {@link #leadershipChanged(boolean)} for its leadership notification. Losing the leadership cancels the active run, so
 * a stale leader cannot finish work after a new leader starts it.
 */
final class LeaderOnlyJobRunner implements AutoCloseable {
    /** Observes health and asks the election for a transfer; it never performs a second election itself. */
    interface Observer {
        /** @param time when a run completed successfully */
        void succeeded(Instant time);

        /** @return the latest durable successful completion, if this job has one */
        default Optional<Instant> lastSuccess() {
            return Optional.empty();
        }

        /** A run exceeded its time limit, or the job has not succeeded within its overdue limit. */
        void overdue();

        /** @param failure a dependency failed; the leadership must stay where it is */
        void dependencyFailed(Exception failure);

        /** @param failure a local failure */
        void localFailed(Exception failure);

        /** Repeated local failures make this leader unhealthy for this job. */
        void transferRequested();
    }

    /**
     * The timing and failure limits of one leader-only job.
     *
     * @param interval          the time between two runs
     * @param timeout           how long one run may take before it is cancelled and restarted
     * @param overdueLimit      how long without a successful run counts as overdue
     * @param localFailureLimit how many local failures in a row request a transfer
     * @param transferPause     the least time between two transfer requests, so that the leadership does not bounce
     */
    record Settings(Duration interval, Duration timeout, Duration overdueLimit, int localFailureLimit,
            Duration transferPause) {
        Settings {
            Objects.requireNonNull(interval, "interval must not be null");
            Objects.requireNonNull(timeout, "timeout must not be null");
            Objects.requireNonNull(overdueLimit, "overdue limit must not be null");
            Objects.requireNonNull(transferPause, "transferPause must not be null");
            if (interval.isZero() || interval.isNegative() || timeout.isZero() || timeout.isNegative()
                    || overdueLimit.isZero() || overdueLimit.isNegative() || transferPause.isNegative()
                    || localFailureLimit < 1) {
                throw new IllegalArgumentException(ErrorMessage.error("E-SGC-71")
                        .message("A leader job's intervals and failure limit must be positive.")
                        .mitigation("Give the runner a positive interval, timeout, overdue limit, and failure limit.")
                        .toString());
            }
        }
    }

    private final TaskScheduler scheduler;
    private final Executor worker;
    private final Clock clock;
    private final Settings settings;
    private final LeaderJob job;
    private final Observer observer;
    private boolean leader;
    private ScheduledFuture<?> ticker;
    private Future<?> activeRun;
    private long activeRunId;
    private Instant activeDeadline;
    private int localFailures;
    private Instant lastTransferRequest = Instant.MIN;
    private Instant overdueReportedFor;
    private final AtomicBoolean wakeScheduled = new AtomicBoolean();
    private boolean wakeAfterRun;

    LeaderOnlyJobRunner(final BackgroundWork background, final Clock clock, final Settings settings,
            final LeaderJob job, final Observer observer) {
        Objects.requireNonNull(background, "background must not be null");
        this.scheduler = background.scheduler();
        this.worker = background.executor();
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.settings = Objects.requireNonNull(settings, "settings must not be null");
        this.job = Objects.requireNonNull(job, "job must not be null");
        this.observer = Objects.requireNonNull(observer, "observer must not be null");
    }

    /** @param isLeader whether this instance leads now; the job starts or stops at once */
    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    synchronized void leadershipChanged(final boolean isLeader) {
        if (this.leader == isLeader) {
            return;
        }
        this.leader = isLeader;
        if (isLeader) {
            this.ticker = this.scheduler.scheduleWithFixedDelay(this::tick, this.scheduler.getClock().instant(),
                    this.settings.interval());
        } else {
            stop();
        }
    }

    /**
     * Runs the job before its next period, on the leader only (ADR-211).
     *
     * @param delay how long the run may wait to gather more work
     */
    // [impl -> dsn~wake-the-apply-by-an-in-memory-commit-signal~1]
    void wake(final Duration delay) {
        // never waits for the runner's lock: the caller may be the instance group's apply thread, which a run's
        // heartbeat waits for
        if (this.wakeScheduled.compareAndSet(false, true)) {
            this.scheduler.schedule(this::woken, this.scheduler.getClock().instant().plus(delay));
        }
    }

    private void woken() {
        this.wakeScheduled.set(false);
        synchronized (this) {
            if (!this.leader) {
                return;
            }
            if (this.activeRun != null) {
                this.wakeAfterRun = true;
                return;
            }
        }
        tick();
    }

    // [impl -> dsn~one-scheduler-one-executor~1]
    private void tick() {
        synchronized (this) {
            if (!this.leader) {
                return;
            }
            reportOverdueHeartbeat();
            if (this.activeRun != null) {
                if (this.clock.instant().isBefore(this.activeDeadline)) {
                    return;
                }
                this.activeRun.cancel(true);
                this.activeRun = null;
                this.observer.overdue();
            }
            final long runId = ++this.activeRunId;
            this.activeDeadline = this.clock.instant().plus(this.settings.timeout());
            final FutureTask<Void> run = new FutureTask<>(() -> run(runId), null);
            this.activeRun = run;
            this.worker.execute(run);
        }
    }

    private void run(final long runId) {
        try {
            this.job.run();
            succeeded(runId);
        } catch (final LeaderJobFailure failure) {
            failed(runId, failure.scope(), failure);
        } catch (final RuntimeException failure) {
            failed(runId, LeaderJobFailureScope.LOCAL, failure);
        }
    }

    private void succeeded(final long runId) {
        final boolean wakeAgain;
        synchronized (this) {
            if (!isActiveLeaderRun(runId)) {
                return;
            }
            this.activeRun = null;
            this.localFailures = 0;
            this.overdueReportedFor = null;
            wakeAgain = this.wakeAfterRun;
            this.wakeAfterRun = false;
        }
        // outside the lock: the heartbeat waits for the instance group, and wakes and ticks must not wait for it
        this.observer.succeeded(this.clock.instant());
        if (wakeAgain) {
            wake(Duration.ZERO);
        }
    }

    private void reportOverdueHeartbeat() {
        this.observer.lastSuccess()
                .filter(success -> this.clock.instant().isAfter(success.plus(this.settings.overdueLimit())))
                .filter(success -> !success.equals(this.overdueReportedFor)).ifPresent(success -> {
                    this.overdueReportedFor = success;
                    this.observer.overdue();
                });
    }

    private synchronized void failed(final long runId, final LeaderJobFailureScope scope, final Exception failure) {
        if (!isActiveLeaderRun(runId)) {
            return;
        }
        this.activeRun = null;
        this.wakeAfterRun = false;
        if (scope == LeaderJobFailureScope.DEPENDENCY) {
            this.observer.dependencyFailed(failure);
            return;
        }
        this.localFailures++;
        this.observer.localFailed(failure);
        if (this.localFailures >= this.settings.localFailureLimit()
                && !this.clock.instant().isBefore(this.lastTransferRequest.plus(this.settings.transferPause()))) {
            this.lastTransferRequest = this.clock.instant();
            this.observer.transferRequested();
        }
    }

    private boolean isActiveLeaderRun(final long runId) {
        return this.leader && this.activeRun != null && this.activeRunId == runId;
    }

    private void stop() {
        this.wakeAfterRun = false;
        if (this.ticker != null) {
            this.ticker.cancel(false);
            this.ticker = null;
        }
        if (this.activeRun != null) {
            this.activeRun.cancel(true);
            this.activeRun = null;
        }
    }

    @Override
    public synchronized void close() {
        this.leader = false;
        stop();
    }

    /**
     * Stops starting runs and lets the active run finish within the wait; a run still active after it is cancelled.
     *
     * @param wait how long the active run may still take
     * @return whether no run was active any more at the end
     */
    boolean drain(final Duration wait) {
        final Future<?> run;
        synchronized (this) {
            this.leader = false;
            if (this.ticker != null) {
                this.ticker.cancel(false);
                this.ticker = null;
            }
            run = this.activeRun;
        }
        if (run == null) {
            return true;
        }
        try {
            run.get(wait.toMillis(), TimeUnit.MILLISECONDS);
            return true;
        } catch (final InterruptedException _) {
            Thread.currentThread().interrupt();
        } catch (final ExecutionException | CancellationException _) {
            return true;
        } catch (final TimeoutException _) {
            // Too slow: cancelled below.
        }
        synchronized (this) {
            stop();
        }
        return false;
    }
}

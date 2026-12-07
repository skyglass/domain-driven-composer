package io.github.skyglass.ddc.gateway;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ScheduledFuture;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * Both registrars on the shared scheduler (ADR-55, ADR-158): every run reports to {@link BackgroundJobs}, and a failed
 * run is logged and recorded while the next one still runs. Leader jobs run on every instance until
 * {@code run-scheduled-jobs-on-the-leader-only} elects a leader.
 */
public final class SharedSchedulerJobs implements InstanceJobRegistrar, LeaderJobRegistrar {
    private static final Logger LOG = System.getLogger(SharedSchedulerJobs.class.getName());
    private final BackgroundWork background;

    /** @param background the shared scheduler and the registry of jobs */
    public SharedSchedulerJobs(final BackgroundWork background) {
        this.background = Objects.requireNonNull(background, "background must not be null");
    }

    // [impl -> dsn~background-jobs-through-registrars~1]
    @Override
    public AutoCloseable register(final String name, final Duration interval, final Duration overdueLimit,
            final Runnable job) {
        return schedule(name, BackgroundJobs.Kind.INSTANCE, interval, overdueLimit, job);
    }

    // [impl -> dsn~background-jobs-through-registrars~1]
    @Override
    public AutoCloseable register(final LeaderJobSettings settings) {
        return schedule(settings.name(), BackgroundJobs.Kind.LEADER, settings.interval(), settings.overdueLimit(),
                settings.job());
    }

    private AutoCloseable schedule(final String name, final BackgroundJobs.Kind kind, final Duration interval,
            final Duration overdueLimit, final Runnable job) {
        final BackgroundJobs.Job reported = background.jobs().register(name, kind, interval, overdueLimit);
        final ScheduledFuture<?> scheduled = background.scheduler().scheduleWithFixedDelay(() -> run(name, reported, job),
                background.scheduler().getClock().instant(), interval);
        return () -> {
            scheduled.cancel(false);
            reported.close();
        };
    }

    static void run(final String name, final BackgroundJobs.Job reported, final Runnable job) {
        reported.started();
        try {
            job.run();
            reported.succeeded();
        } catch (final RuntimeException failure) {
            reported.failed(failure);
            LOG.log(Level.WARNING, () -> ErrorMessage.warning("W-GW-4")
                    .message("A run of the job {{job}} failed with {{failure}}; it runs again after its interval.", name,
                            failure.getClass().getName())
                    .mitigation("See the job's last failure in /actuator/jobs and the job's own log entries.").toString());
        }
    }
}

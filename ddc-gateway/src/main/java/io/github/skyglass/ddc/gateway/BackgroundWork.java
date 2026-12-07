package io.github.skyglass.ddc.gateway;

import java.util.Objects;
import java.util.concurrent.Executor;

import org.springframework.scheduling.TaskScheduler;

/**
 * The shared scheduler and executor of all background work (ADR-55), with the registry every periodic job reports to
 * (ADR-158). A class that needs background work receives this; none creates a thread, an executor, or a scheduler.
 *
 * @param scheduler the scheduler of timed work: periodic jobs, retries, delays
 * @param executor the executor of asynchronous work
 * @param jobs the registry every periodic job reports to
 */
public record BackgroundWork(TaskScheduler scheduler, Executor executor, BackgroundJobs jobs) {

    /** Validates the parts. */
    public BackgroundWork {
        Objects.requireNonNull(scheduler, "scheduler must not be null");
        Objects.requireNonNull(executor, "executor must not be null");
        Objects.requireNonNull(jobs, "jobs must not be null");
    }
}

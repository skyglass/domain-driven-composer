package net.skycomposer.sgc.gateway;

import java.time.Duration;

/** A leader job's registration; close it to stop and unregister the job. */
@FunctionalInterface
public interface LeaderJobRegistration extends AutoCloseable {
    /** Stops the job and removes it from the leadership notifications. */
    @Override
    void close();

    /**
     * Asks for a run before the next period, on the leader only: wakes coalesce into one run, a wake during a run
     * starts one more run after it succeeds, and a wake on a follower is dropped, so the period stays the fallback.
     *
     * @param delay how long the run may wait to gather more work
     */
    default void wake(final Duration delay) {
        // a job that only runs by its period ignores wakes
    }
}

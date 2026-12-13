package io.github.skyglass.ddc.gateway;

/** A leader job's registration; close it to stop and unregister the job. */
@FunctionalInterface
public interface LeaderJobRegistration extends AutoCloseable {
    /** Stops the job and removes it from the leadership notifications. */
    @Override
    void close();
}

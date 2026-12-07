package io.github.skyglass.ddc.gateway;

/**
 * Registers a job that runs once across the installation (ADR-158). Until {@code run-scheduled-jobs-on-the-leader-only}
 * elects a leader, it runs on every instance, which only idempotent jobs may rely on.
 */
public interface LeaderJobRegistrar {

    /**
     * @param settings the job
     * @return closes the registration: no further run starts
     */
    AutoCloseable register(LeaderJobSettings settings);
}

package io.github.skyglass.ddc.gateway;

/**
 * Registers recurring work that runs once across the installation, on the leader of the instance group only, started
 * and stopped by its leadership (ADR-158, ADR-196).
 */
public interface LeaderJobRegistrar {
    /**
     * @param settings the job's stable identity and timing limits
     * @param job      the leader-owned work
     * @return a handle that unregisters the job
     */
    LeaderJobRegistration register(LeaderJobSettings settings, LeaderJob job);
}

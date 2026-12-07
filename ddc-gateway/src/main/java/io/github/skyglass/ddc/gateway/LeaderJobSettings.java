package io.github.skyglass.ddc.gateway;

import java.time.Duration;
import java.util.Objects;

/**
 * A job that runs once across the installation (ADR-158).
 *
 * @param name the job's name, unique in the installation
 * @param interval the wait between the end of one run and the start of the next
 * @param overdueLimit how long after its last success the job counts as overdue
 * @param job the work of one run; a failure is reported and the next run happens as usual
 */
public record LeaderJobSettings(String name, Duration interval, Duration overdueLimit, Runnable job) {

    /** Validates the settings. */
    public LeaderJobSettings {
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(interval, "interval must not be null");
        Objects.requireNonNull(overdueLimit, "overdueLimit must not be null");
        Objects.requireNonNull(job, "job must not be null");
    }
}

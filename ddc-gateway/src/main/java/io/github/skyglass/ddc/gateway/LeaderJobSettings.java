package io.github.skyglass.ddc.gateway;

import java.time.Duration;
import java.util.Objects;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * The stable identity and timing limits of one leader-only job (ADR-196).
 *
 * @param kind         the job's stable name
 * @param interval     the time between two runs
 * @param overdueLimit how long without a successful run counts as overdue
 * @param runTimeout   how long one run may take before it is cancelled; zero for the instance group's request timeout
 */
public record LeaderJobSettings(String kind, Duration interval, Duration overdueLimit, Duration runTimeout) {
    /** Validates one registration. */
    public LeaderJobSettings {
        Objects.requireNonNull(kind, "kind must not be null");
        Objects.requireNonNull(interval, "interval must not be null");
        Objects.requireNonNull(overdueLimit, "overdue limit must not be null");
        Objects.requireNonNull(runTimeout, "run timeout must not be null");
        if (kind.isBlank() || interval.isZero() || interval.isNegative() || overdueLimit.isZero()
                || overdueLimit.isNegative() || runTimeout.isNegative()) {
            throw new IllegalArgumentException(ErrorMessage.error("E-DDC-70")
                    .message("A leader job's kind and timing limits must be positive.")
                    .mitigation("Register the job with a kind, a positive interval and overdue limit, and a run "
                            + "timeout of zero or more.")
                    .toString());
        }
    }

    /**
     * A job whose runs take at most the instance group's request timeout.
     *
     * @param kind         the job's stable name
     * @param interval     the time between two runs
     * @param overdueLimit how long without a successful run counts as overdue
     */
    public LeaderJobSettings(final String kind, final Duration interval, final Duration overdueLimit) {
        this(kind, interval, overdueLimit, Duration.ZERO);
    }
}

package io.github.skyglass.ddc.gateway;

import java.util.Objects;

/** A leader job's classified failure. */
public final class LeaderJobFailure extends Exception {
    private static final long serialVersionUID = 1L;
    private final LeaderJobFailureScope scope;

    /**
     * @param scope   the failure's scope
     * @param message a safe operational description
     * @param cause   the failure
     */
    public LeaderJobFailure(final LeaderJobFailureScope scope, final String message, final Throwable cause) {
        super(message, cause);
        this.scope = Objects.requireNonNull(scope, "scope must not be null");
    }

    /** @return the failure's scope */
    public LeaderJobFailureScope scope() {
        return this.scope;
    }
}

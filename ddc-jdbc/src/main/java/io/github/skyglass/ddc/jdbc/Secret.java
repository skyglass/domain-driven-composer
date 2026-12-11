package io.github.skyglass.ddc.jdbc;

/**
 * A password, client secret, or token of a login, which no log, exception, or {@code toString()} shows (ADR-136).
 */
final class Secret {
    private final String value;

    private Secret(final String value) {
        this.value = value;
    }

    /**
     * @param value the secret's value, empty when none was given
     * @return the secret
     */
    static Secret of(final String value) {
        return new Secret(value == null ? "" : value);
    }

    /** @return whether no value was given */
    boolean isBlank() {
        return this.value.isBlank();
    }

    /** @return the value, for the login message only */
    String reveal() {
        return this.value;
    }

    @Override
    public String toString() {
        return "***";
    }
}

package io.github.skyglass.ddc.identity.spi;

import java.util.Objects;

/** An access token that never shows its contents in a log, a message, or an exception (ADR-136). */
public final class AccessToken {
    private static final String REDACTED = "***";
    private final String value;

    private AccessToken(final String value) {
        this.value = value;
    }

    /**
     * @param value the token, as the identity provider issued it or the client gave it
     * @return the token, which shows {@code ***} everywhere
     */
    public static AccessToken of(final String value) {
        return new AccessToken(Objects.requireNonNull(value, "value must not be null"));
    }

    /** @return the token itself, only for the one message that carries it to the database or the provider */
    public String value() {
        return this.value;
    }

    /** @return {@code ***} */
    @Override
    public String toString() {
        return REDACTED;
    }
}

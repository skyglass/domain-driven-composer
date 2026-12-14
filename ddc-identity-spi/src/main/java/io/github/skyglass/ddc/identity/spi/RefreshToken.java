package io.github.skyglass.ddc.identity.spi;

import java.util.Objects;

/** A person's refresh token, which shows {@code ***} everywhere, so that no log or message carries it (ADR-136). */
public final class RefreshToken {
    private static final String REDACTED = "***";
    private final String value;

    private RefreshToken(final String value) {
        this.value = value;
    }

    /**
     * @param value the refresh token, as the identity provider issued it
     * @return the refresh token
     */
    public static RefreshToken of(final String value) {
        return new RefreshToken(Objects.requireNonNull(value, "value must not be null"));
    }

    /** @return the refresh token itself, only for the one request that exchanges it at the identity provider */
    public String value() {
        return this.value;
    }

    /** @return {@code ***} */
    @Override
    public String toString() {
        return REDACTED;
    }
}

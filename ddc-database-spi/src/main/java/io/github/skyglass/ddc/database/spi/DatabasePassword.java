package io.github.skyglass.ddc.database.spi;

import java.util.Arrays;
import java.util.Objects;

/** A database password that never shows itself in a log, a message, or an exception (ADR-136). */
public final class DatabasePassword {
    private static final String REDACTED = "***";
    private final char[] value;

    private DatabasePassword(final char[] value) {
        this.value = value;
    }

    /**
     * @param value the password; the password keeps its own copy
     * @return the password, which shows {@code ***} everywhere
     */
    public static DatabasePassword of(final char[] value) {
        return new DatabasePassword(Objects.requireNonNull(value, "value must not be null").clone());
    }

    /** @return a copy of the password, only for the one message that carries it to the database */
    public char[] value() {
        return this.value.clone();
    }

    @Override
    public boolean equals(final Object other) {
        return other instanceof DatabasePassword password && Arrays.equals(this.value, password.value);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(this.value);
    }

    /** @return {@code ***} */
    @Override
    public String toString() {
        return REDACTED;
    }
}

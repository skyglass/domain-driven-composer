package io.github.skyglass.ddc.gateway;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.Function;

import io.github.skyglass.ddc.errors.ErrorMessage;

/** A secret value that never shows its contents in a log, a message, or JSON (ADR-136, ADR-137). */
public final class Secret {
    private static final String REDACTED = "***";
    private final char[] characters;

    private Secret(final char[] characters) {
        this.characters = characters;
    }

    /**
     * @param value the secret's text, as a secret store read it
     * @return the value, which shows {@code ***} everywhere
     * @throws IllegalArgumentException if the value is blank
     */
    // [impl -> dsn~secrets-from-vault~1]
    public static Secret of(final String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(ErrorMessage.error("E-DDC-7").message("A secret value is blank.")
                    .mitigation("Write the secret's value where its reference points.").toString());
        }
        return new Secret(value.toCharArray());
    }

    /**
     * Gives a short-lived copy of the characters to the one operation that needs them, and wipes it afterwards.
     *
     * @param operation the operation that uses the secret
     * @param <T>       its result's type
     * @return the operation's result
     */
    public <T> T use(final Function<char[], T> operation) {
        final char[] copy = Arrays.copyOf(this.characters, this.characters.length);
        try {
            return Objects.requireNonNull(operation, "operation must not be null").apply(copy);
        } finally {
            Arrays.fill(copy, '\0');
        }
    }

    /** @return {@code ***} */
    @Override
    public String toString() {
        return REDACTED;
    }
}

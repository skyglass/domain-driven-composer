package io.github.skyglass.ddc.errors;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A message of the product with its stable code and at least one mitigation (ADR-48):
 * {@code ErrorMessage.error(code).message("The secret {{location}} is unavailable.", location).mitigation("Check
 * ...")}. A code is {@code E-} for an error, {@code W-} for a warning, or {@code F-} for a failure that stops the
 * gateway, followed by the module's prefix of {@code error_code_config.yml} and an index. A parameter {@code {{name}}}
 * is quoted when it is text ({@code 'value'}), {@code {{name|uq}}} never; a missing value shows {@code <null>}.
 *
 * <p>
 * The message exists only once a mitigation is given: {@link #message} returns a {@link Draft}, which has no text of its
 * own, so a message without a mitigation cannot be built.
 */
public final class ErrorMessage {
    private static final Pattern CODE_SHAPE = Pattern.compile("([EWF])-[A-Z]+-[1-9]\\d*");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([A-Za-z][A-Za-z0-9]*)(\\|uq)?}}");

    private final String code;
    private final String message;
    private final List<String> mitigations;

    private ErrorMessage(final String code, final String message, final List<String> mitigations) {
        this.code = code;
        this.message = message;
        this.mitigations = List.copyOf(mitigations);
    }

    /**
     * @param code an error's code, {@code E-<MODULE>-<n>}
     * @return the start of the message
     * @throws IllegalArgumentException if the code is no error's code
     */
    // [impl -> dsn~error-codes-with-mitigations~1]
    public static Start error(final String code) {
        return new Start(checked(code, 'E'));
    }

    /**
     * @param code a warning's code, {@code W-<MODULE>-<n>}
     * @return the start of the message
     * @throws IllegalArgumentException if the code is no warning's code
     */
    public static Start warning(final String code) {
        return new Start(checked(code, 'W'));
    }

    /**
     * @param code the code of a failure that stops the gateway, {@code F-<MODULE>-<n>}
     * @return the start of the message
     * @throws IllegalArgumentException if the code is no failure's code
     */
    public static Start failure(final String code) {
        return new Start(checked(code, 'F'));
    }

    /**
     * @param mitigation another thing a person can do, with {@code {{name}}} parameters
     * @param parameters the parameters' values, in the order of the placeholders
     * @return the message with the mitigation added
     */
    public ErrorMessage mitigation(final String mitigation, final Object... parameters) {
        final List<String> all = new ArrayList<>(this.mitigations);
        all.add(format(mitigation, parameters));
        return new ErrorMessage(this.code, this.message, all);
    }

    /** @return the message's code, for example {@code E-GW-1} */
    public String code() {
        return this.code;
    }

    /**
     * @return {@code <code>: <message> <mitigation>}, or the mitigations as a list below the message when there are
     *         several
     */
    @Override
    public String toString() {
        if (this.mitigations.size() == 1) {
            return this.code + ": " + this.message + " " + this.mitigations.getFirst();
        }
        final StringBuilder text = new StringBuilder(this.code).append(": ").append(this.message)
                .append("\nKnown mitigations:");
        this.mitigations.forEach(mitigation -> text.append("\n* ").append(mitigation));
        return text.toString();
    }

    private static String checked(final String code, final char kind) {
        final Matcher matcher = CODE_SHAPE.matcher(Objects.requireNonNull(code, "code must not be null"));
        if (!matcher.matches() || matcher.group(1).charAt(0) != kind) {
            throw new IllegalArgumentException("'" + code + "' is no code of kind " + kind
                    + "-<MODULE>-<n>; write it as error_code_config.yml registers the module's prefix.");
        }
        return code;
    }

    // [impl -> dsn~error-codes-with-mitigations~1]
    static String format(final String template, final Object... parameters) {
        if (template == null || template.isBlank()) {
            throw new IllegalArgumentException("A message and a mitigation must not be blank.");
        }
        final Matcher placeholder = PLACEHOLDER.matcher(template);
        final StringBuilder text = new StringBuilder();
        int index = 0;
        while (placeholder.find()) {
            final Object value = index < parameters.length ? parameters[index] : null;
            ++index;
            placeholder.appendReplacement(text, Matcher.quoteReplacement(render(value, placeholder.group(2) == null)));
        }
        placeholder.appendTail(text);
        if (index != parameters.length) {
            throw new IllegalArgumentException("The template '" + template + "' has " + index + " placeholder(s), but "
                    + parameters.length + " value(s) were given.");
        }
        return text.toString();
    }

    private static String render(final Object value, final boolean quoted) {
        if (value == null) {
            return "<null>";
        }
        final boolean text = !(value instanceof Number || value instanceof Boolean);
        return quoted && text ? "'" + value + "'" : String.valueOf(value);
    }

    /** The code of a message, before its text. */
    public static final class Start {
        private final String code;

        private Start(final String code) {
            this.code = code;
        }

        /**
         * @param message    what happened, with {@code {{name}}} parameters
         * @param parameters the parameters' values, in the order of the placeholders
         * @return the message, which still needs a mitigation
         */
        public Draft message(final String message, final Object... parameters) {
            return new Draft(this.code, format(message, parameters));
        }
    }

    /** A message that has no mitigation yet, and so no text. */
    public static final class Draft {
        private final String code;
        private final String message;

        private Draft(final String code, final String message) {
            this.code = code;
            this.message = message;
        }

        /**
         * @param mitigation what a person can do, with {@code {{name}}} parameters
         * @param parameters the parameters' values, in the order of the placeholders
         * @return the complete message
         */
        // [impl -> dsn~error-codes-with-mitigations~1]
        public ErrorMessage mitigation(final String mitigation, final Object... parameters) {
            return new ErrorMessage(this.code, this.message, List.of(format(mitigation, parameters)));
        }

        /**
         * @return never
         * @throws IllegalStateException always: a message without a mitigation has no text (ADR-48)
         */
        @Override
        public String toString() {
            throw new IllegalStateException("The message " + this.code + " has no mitigation yet; add .mitigation(...)"
                    + " before using it (ADR-48).");
        }
    }
}

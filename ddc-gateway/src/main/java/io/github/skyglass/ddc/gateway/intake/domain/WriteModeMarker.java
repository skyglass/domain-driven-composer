package io.github.skyglass.ddc.gateway.intake.domain;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jmolecules.ddd.annotation.ValueObject;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * The leading {@code ddc:} comment of a statement, which chooses its transaction's write mode and may carry its
 * idempotency key (ADR-150, {@code dom~write-mode-marker~1}).
 *
 * @param mode           the write mode it chooses
 * @param idempotencyKey the transaction's idempotency key, only of an asynchronous write
 */
@ValueObject
public record WriteModeMarker(WriteMode mode, Optional<String> idempotencyKey) {
    private static final Pattern LEADING = Pattern.compile("^\\s*/\\*\\s*ddc:(.*?)\\*/", Pattern.CASE_INSENSITIVE
            | Pattern.DOTALL);
    private static final Pattern VALUE = Pattern.compile("^(async|sync)(?:\\s+key='([^'\\s]+)')?$",
            Pattern.CASE_INSENSITIVE);

    /** The SQLSTATE of a marker that cannot be read: a syntax error. */
    public static final String UNREADABLE = "42601";

    /**
     * What a statement's leading comment says.
     *
     * @param marker  the marker; empty when the statement has none
     * @param refusal why a leading {@code ddc:} comment is refused, with its error code and mitigation
     */
    public record Reading(Optional<WriteModeMarker> marker, Optional<String> refusal) {
    }

    /**
     * @param statement a statement as the client sent it
     * @return its marker, none, or the refusal of a {@code ddc:} comment that is no marker
     */
    public static Reading read(final String statement) {
        final Matcher leading = LEADING.matcher(statement);
        if (!leading.find()) {
            return new Reading(Optional.empty(), Optional.empty());
        }
        final String value = leading.group(1).strip();
        final Matcher matcher = VALUE.matcher(value);
        if (matcher.matches()) {
            final WriteMode mode = "async".equals(matcher.group(1).toLowerCase(Locale.ROOT)) ? WriteMode.ASYNCHRONOUS
                    : WriteMode.SYNCHRONOUS;
            final Optional<String> key = Optional.ofNullable(matcher.group(2));
            if (mode == WriteMode.ASYNCHRONOUS || key.isEmpty()) {
                return new Reading(Optional.of(new WriteModeMarker(mode, key)), Optional.empty());
            }
        }
        return new Reading(Optional.empty(), Optional.of(ErrorMessage.error("E-DDC-99")
                .message("The leading comment ddc: {{value}} is no write mode marker.", value)
                .mitigation("Write /* ddc: async */ or /* ddc: sync */, and a key only as "
                        + "/* ddc: async key='<key>' */.").toString()));
    }
}

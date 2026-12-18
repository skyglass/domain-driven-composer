package net.skycomposer.sgc.gateway.intake.domain;

import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jmolecules.ddd.annotation.ValueObject;

import net.skycomposer.sgc.errors.ErrorMessage;

/**
 * The leading {@code sgc:} comment of a statement, which chooses its transaction's write mode and may carry its
 * idempotency key, its producer, and its deadline (ADR-150, {@code dom~write-mode-marker~1}).
 *
 * @param mode           the write mode it chooses
 * @param idempotencyKey the transaction's idempotency key, only of an asynchronous write
 * @param producer       the transaction's producer, only of an asynchronous write
 * @param deadline       how long after its acceptance the transaction may still be applied, only of an asynchronous
 *                       write
 */
@ValueObject
public record WriteModeMarker(WriteMode mode, Optional<String> idempotencyKey, Optional<Producer> producer,
        Optional<Duration> deadline) {
    private static final Pattern LEADING = Pattern.compile("^\\s*/\\*\\s*sgc:(.*?)\\*/", Pattern.CASE_INSENSITIVE
            | Pattern.DOTALL);
    private static final Pattern VALUE = Pattern.compile("^(async|sync)(?:\\s+key='([^'\\s]+)')?"
            + "(?:\\s+producer='([^'\\s]+)'\\s+epoch='([1-9][0-9]{0,17})'\\s+seq='([1-9][0-9]{0,17})')?"
            + "(?:\\s+deadline='([0-9]{1,9})\\s*(ms|s|min)')?$", Pattern.CASE_INSENSITIVE);

    /** The SQLSTATE of a marker that cannot be read: a syntax error. */
    public static final String UNREADABLE = "42601";

    /** Validates the marker. */
    public WriteModeMarker {
        Objects.requireNonNull(mode, "mode must not be null");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
        Objects.requireNonNull(producer, "producer must not be null");
        Objects.requireNonNull(deadline, "deadline must not be null");
    }

    /**
     * A marker without a producer and a deadline.
     *
     * @param mode           the write mode it chooses
     * @param idempotencyKey the transaction's idempotency key, only of an asynchronous write
     */
    public WriteModeMarker(final WriteMode mode, final Optional<String> idempotencyKey) {
        this(mode, idempotencyKey, Optional.empty(), Optional.empty());
    }

    /**
     * The producer of an asynchronous transaction.
     *
     * @param name     the producer's name
     * @param epoch    its epoch, from 1
     * @param sequence the transaction's sequence number in the epoch, from 1
     */
    public record Producer(String name, long epoch, long sequence) {
        /** Validates the producer. */
        public Producer {
            Objects.requireNonNull(name, "name must not be null");
        }
    }

    /**
     * What a statement's leading comment says.
     *
     * @param marker  the marker; empty when the statement has none
     * @param refusal why a leading {@code sgc:} comment is refused, with its error code and mitigation
     */
    public record Reading(Optional<WriteModeMarker> marker, Optional<String> refusal) {
    }

    /**
     * @param statement a statement as the client sent it
     * @return its marker, none, or the refusal of a {@code sgc:} comment that is no marker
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
            final Optional<Producer> producer = Optional.ofNullable(matcher.group(3)).map(name -> new Producer(name,
                    Long.parseLong(matcher.group(4)), Long.parseLong(matcher.group(5))));
            final Optional<Duration> deadline = Optional.ofNullable(matcher.group(6))
                    .map(amount -> duration(Long.parseLong(amount), matcher.group(7)));
            if (mode == WriteMode.ASYNCHRONOUS || key.isEmpty() && producer.isEmpty() && deadline.isEmpty()) {
                return new Reading(Optional.of(new WriteModeMarker(mode, key, producer, deadline)), Optional.empty());
            }
        }
        return new Reading(Optional.empty(), Optional.of(ErrorMessage.error("E-SGC-99")
                .message("The leading comment sgc: {{value}} is no write mode marker.", value)
                .mitigation("Write /* sgc: async */ or /* sgc: sync */; an asynchronous write may add, in this order, "
                        + "key='<key>', producer='<name>' epoch='<n>' seq='<n>' with numbers from 1, and "
                        + "deadline='<n> ms|s|min'.").toString()));
    }

    private static Duration duration(final long amount, final String unit) {
        return switch (unit.toLowerCase(Locale.ROOT)) {
            case "ms" -> Duration.ofMillis(amount);
            case "s" -> Duration.ofSeconds(amount);
            default -> Duration.ofMinutes(amount);
        };
    }
}

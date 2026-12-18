package net.skycomposer.sgc.gateway.intake.domain;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    private static final Pattern VALUE = Pattern.compile("^(async|sync)(\\s.*)?$", Pattern.CASE_INSENSITIVE
            | Pattern.DOTALL);
    private static final Pattern ATTRIBUTE = Pattern.compile("\\G\\s+([a-z]+)='([^']+)'", Pattern.CASE_INSENSITIVE);
    private static final Pattern NAME = Pattern.compile("[^'\\s]+");
    private static final Pattern NUMBER = Pattern.compile("[1-9]\\d{0,17}");
    private static final Pattern DURATION = Pattern.compile("(\\d{1,9})\\s*(ms|s|min)", Pattern.CASE_INSENSITIVE);
    private static final String ATTRIBUTE_KEY = "key";
    private static final String ATTRIBUTE_PRODUCER = "producer";
    private static final String ATTRIBUTE_EPOCH = "epoch";
    private static final String ATTRIBUTE_SEQ = "seq";
    private static final String ATTRIBUTE_DEADLINE = "deadline";
    private static final List<String> ATTRIBUTES = List.of(ATTRIBUTE_KEY, ATTRIBUTE_PRODUCER, ATTRIBUTE_EPOCH,
            ATTRIBUTE_SEQ, ATTRIBUTE_DEADLINE);
    private static final List<String> PRODUCER_ATTRIBUTES = List.of(ATTRIBUTE_PRODUCER, ATTRIBUTE_EPOCH,
            ATTRIBUTE_SEQ);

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
        final Optional<WriteModeMarker> marker = matcher.matches() ? attributes(matcher.group(2))
                .flatMap(attributes -> marker(matcher.group(1), attributes)) : Optional.empty();
        if (marker.isPresent()) {
            return new Reading(marker, Optional.empty());
        }
        return new Reading(Optional.empty(), Optional.of(ErrorMessage.error("E-SGC-99")
                .message("The leading comment sgc: {{value}} is no write mode marker.", value)
                .mitigation("Write /* sgc: async */ or /* sgc: sync */; an asynchronous write may add, in this order, "
                        + "key='<key>', producer='<name>' epoch='<n>' seq='<n>' with numbers from 1, and "
                        + "deadline='<n> ms|s|min'.").toString()));
    }

    /** @return the attributes by name, empty when one is unknown, repeated, or out of order */
    private static Optional<Map<String, String>> attributes(final String text) {
        final Map<String, String> attributes = new HashMap<>();
        if (text == null) {
            return Optional.of(attributes);
        }
        final Matcher attribute = ATTRIBUTE.matcher(text);
        int last = -1;
        int end = 0;
        while (attribute.find()) {
            end = attribute.end();
            final int index = ATTRIBUTES.indexOf(attribute.group(1).toLowerCase(Locale.ROOT));
            if (index <= last) {
                return Optional.empty();
            }
            last = index;
            attributes.put(ATTRIBUTES.get(index), attribute.group(2));
        }
        return end == text.length() ? Optional.of(attributes) : Optional.empty();
    }

    /** @return the marker of valid attributes; a synchronous marker has none */
    private static Optional<WriteModeMarker> marker(final String modeName, final Map<String, String> attributes) {
        final WriteMode mode = "async".equals(modeName.toLowerCase(Locale.ROOT)) ? WriteMode.ASYNCHRONOUS
                : WriteMode.SYNCHRONOUS;
        final boolean producerComplete = PRODUCER_ATTRIBUTES.stream().allMatch(attributes::containsKey);
        final boolean producerAbsent = PRODUCER_ATTRIBUTES.stream().noneMatch(attributes::containsKey);
        if (mode == WriteMode.SYNCHRONOUS && !attributes.isEmpty() || !producerComplete && !producerAbsent
                || !valid(attributes.get(ATTRIBUTE_KEY), NAME) || !valid(attributes.get(ATTRIBUTE_PRODUCER), NAME)
                || !valid(attributes.get(ATTRIBUTE_EPOCH), NUMBER) || !valid(attributes.get(ATTRIBUTE_SEQ), NUMBER)
                || !valid(attributes.get(ATTRIBUTE_DEADLINE), DURATION)) {
            return Optional.empty();
        }
        final Optional<Producer> producer = producerComplete ? Optional.of(new Producer(
                attributes.get(ATTRIBUTE_PRODUCER), Long.parseLong(attributes.get(ATTRIBUTE_EPOCH)),
                Long.parseLong(attributes.get(ATTRIBUTE_SEQ)))) : Optional.empty();
        final Optional<Duration> deadline = Optional.ofNullable(attributes.get(ATTRIBUTE_DEADLINE))
                .map(DURATION::matcher).filter(Matcher::matches)
                .map(found -> duration(Long.parseLong(found.group(1)), found.group(2)));
        return Optional.of(new WriteModeMarker(mode, Optional.ofNullable(attributes.get(ATTRIBUTE_KEY)), producer,
                deadline));
    }

    private static boolean valid(final String value, final Pattern pattern) {
        return value == null || pattern.matcher(value).matches();
    }

    private static Duration duration(final long amount, final String unit) {
        return switch (unit.toLowerCase(Locale.ROOT)) {
            case "ms" -> Duration.ofMillis(amount);
            case "s" -> Duration.ofSeconds(amount);
            default -> Duration.ofMinutes(amount);
        };
    }
}

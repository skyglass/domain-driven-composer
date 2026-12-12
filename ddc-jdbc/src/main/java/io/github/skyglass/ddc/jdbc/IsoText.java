package io.github.skyglass.ddc.jdbc;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Reads the date-times the gateway writes, {@code 2026-12-10T12:00:00.123456+01:00} as {@code java.time} prints them,
 * without the JDK's general parser, whose optional sections copy their state for every value; any other text goes to
 * that parser, which gives the same value or the same refusal.
 */
final class IsoText {
    private static final int SHORTEST = "2026-12-10T12:00".length();
    private static final long NANOS_PER_SECOND = 1_000_000_000L;

    private IsoText() {
    }

    /**
     * @param text a date-time with an offset
     * @return its value
     * @throws java.time.format.DateTimeParseException if the text is not a date-time with an offset
     */
    static OffsetDateTime offsetDateTime(final String text) {
        final OffsetDateTime read = readOffsetDateTime(text);
        return read != null ? read : OffsetDateTime.parse(text);
    }

    /**
     * @param text a date-time without an offset
     * @return its value
     * @throws java.time.format.DateTimeParseException if the text is not a date-time
     */
    static LocalDateTime localDateTime(final String text) {
        final LocalDateTime read = readLocalDateTime(text, text.length());
        return read != null ? read : LocalDateTime.parse(text);
    }

    private static OffsetDateTime readOffsetDateTime(final String text) {
        final int length = text.length();
        if (length <= SHORTEST) {
            return null;
        }
        final int end;
        final ZoneOffset offset;
        if (text.charAt(length - 1) == 'Z') {
            end = length - 1;
            offset = ZoneOffset.UTC;
        } else {
            end = Math.max(text.lastIndexOf('+'), text.lastIndexOf('-'));
            if (end < SHORTEST) {
                return null;
            }
            try {
                offset = ZoneOffset.of(text.substring(end));
            } catch (final DateTimeException unreadable) {
                return null;
            }
        }
        final LocalDateTime local = readLocalDateTime(text, end);
        return local == null ? null : OffsetDateTime.of(local, offset);
    }

    private static LocalDateTime readLocalDateTime(final String text, final int end) {
        if (end < SHORTEST || text.charAt(4) != '-' || text.charAt(7) != '-' || text.charAt(10) != 'T'
                || text.charAt(13) != ':') {
            return null;
        }
        final int year = digits(text, 0, 4);
        final int month = digits(text, 5, 2);
        final int day = digits(text, 8, 2);
        final int hour = digits(text, 11, 2);
        final int minute = digits(text, 14, 2);
        final long seconds = secondsInNanos(text, end);
        if (year < 0 || month < 0 || day < 0 || hour < 0 || minute < 0 || seconds < 0) {
            return null;
        }
        try {
            return LocalDateTime.of(year, month, day, hour, minute, (int) (seconds / NANOS_PER_SECOND),
                    (int) (seconds % NANOS_PER_SECOND));
        } catch (final DateTimeException invalid) {
            return null;
        }
    }

    /**
     * @return the seconds and their fraction after {@code hh:mm}, up to {@code end}, in nanoseconds: 0 when there are
     *         none, -1 when they are not {@code :ss} with an optional fraction of 1 to 9 digits
     */
    private static long secondsInNanos(final String text, final int end) {
        if (end == SHORTEST) {
            return 0;
        }
        if (end < SHORTEST + 3 || text.charAt(SHORTEST) != ':') {
            return -1;
        }
        final int second = digits(text, SHORTEST + 1, 2);
        final int fraction = SHORTEST + 3;
        final int nano = end == fraction ? 0 : nanos(text, fraction, end);
        return second < 0 || nano < 0 ? -1 : second * NANOS_PER_SECOND + nano;
    }

    /** @return the nanoseconds of a fraction {@code .f} that starts at {@code start}, or -1 when it is not one */
    private static int nanos(final String text, final int start, final int end) {
        final int places = end - start - 1;
        if (text.charAt(start) != '.' || places < 1 || places > 9) {
            return -1;
        }
        int nano = digits(text, start + 1, places);
        for (int place = places; place < 9 && nano >= 0; place++) {
            nano *= 10;
        }
        return nano;
    }

    /** @return the number the digits spell, or -1 when one of them is not a digit */
    private static int digits(final String text, final int start, final int count) {
        int value = 0;
        for (int index = start; index < start + count; index++) {
            final char digit = text.charAt(index);
            if (digit < '0' || digit > '9') {
                return -1;
            }
            value = value * 10 + digit - '0';
        }
        return value;
    }
}

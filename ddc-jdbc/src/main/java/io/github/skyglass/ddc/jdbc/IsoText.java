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
        int second = 0;
        int nano = 0;
        if (end > SHORTEST) {
            if (end < SHORTEST + 3 || text.charAt(SHORTEST) != ':') {
                return null;
            }
            second = digits(text, SHORTEST + 1, 2);
            final int fraction = SHORTEST + 3;
            if (end > fraction) {
                final int places = end - fraction - 1;
                if (text.charAt(fraction) != '.' || places < 1 || places > 9) {
                    return null;
                }
                nano = digits(text, fraction + 1, places);
                for (int place = places; place < 9 && nano >= 0; place++) {
                    nano *= 10;
                }
            }
        }
        if (year < 0 || month < 0 || day < 0 || hour < 0 || minute < 0 || second < 0 || nano < 0) {
            return null;
        }
        try {
            return LocalDateTime.of(year, month, day, hour, minute, second, nano);
        } catch (final DateTimeException invalid) {
            return null;
        }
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

package io.github.skyglass.ddc.database.postgresql;

import java.math.BigInteger;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.skyglass.ddc.database.spi.StructureCatalog.ColumnType;

/**
 * Which literals PostgreSQL's input function of a column type refuses in every session, whatever its settings (ADR-208,
 * measured on PostgreSQL 18, 2026-12-14). A rule refuses only text that can never be read: what a later version or a
 * setting might read passes, and dates, times, intervals, and money, whose input depends on the session, always pass.
 */
final class PostgresqlLiteralSyntax {
    private static final String INVALID_TEXT = "22P02";
    private static final String OUT_OF_RANGE = "22003";
    private static final String TOO_LONG = "22001";
    private static final Pattern INTEGER = Pattern.compile("[+-]?\\d+");
    private static final Pattern DECIMAL = Pattern.compile("[+-]?(\\d+\\.\\d*|\\.\\d+)");
    private static final Pattern DIGIT = Pattern.compile(".*\\d.*", Pattern.DOTALL);
    private static final Set<String> SPECIAL_NUMBERS = Set.of("nan", "infinity", "+infinity", "-infinity", "inf",
            "+inf", "-inf");
    private static final Pattern JSON_NUMBER = Pattern.compile("-?(0|[1-9]\\d*)(\\.\\d+)?([eE][+-]?\\d+)?");
    private static final int JSON_DEPTH = 1000;

    private PostgresqlLiteralSyntax() {
    }

    /**
     * @param column  the column's type
     * @param literal the literal's text
     * @return the SQLSTATE of PostgreSQL's certain refusal; empty when it may read the literal
     */
    static Optional<String> refusal(final ColumnType column, final String literal) {
        if (!column.schema().equals("pg_catalog")) {
            return Optional.empty();
        }
        final String text = literal.strip();
        return switch (column.name()) {
            case "int2" -> integer(text, BigInteger.valueOf(Short.MIN_VALUE), BigInteger.valueOf(Short.MAX_VALUE));
            case "int4" -> integer(text, BigInteger.valueOf(Integer.MIN_VALUE),
                    BigInteger.valueOf(Integer.MAX_VALUE));
            case "int8" -> integer(text, BigInteger.valueOf(Long.MIN_VALUE), BigInteger.valueOf(Long.MAX_VALUE));
            case "numeric", "float4", "float8" -> DIGIT.matcher(text).matches()
                    || SPECIAL_NUMBERS.contains(text.toLowerCase(Locale.ROOT)) ? Optional.empty()
                            : Optional.of(INVALID_TEXT);
            case "bool" -> bool(text.toLowerCase(Locale.ROOT)) ? Optional.empty() : Optional.of(INVALID_TEXT);
            case "uuid" -> uuid(text) ? Optional.empty() : Optional.of(INVALID_TEXT);
            case "json", "jsonb" -> new Json(literal).valid() ? Optional.empty() : Optional.of(INVALID_TEXT);
            case "varchar", "bpchar" -> column.length().isPresent() && tooLong(literal, column.length().getAsInt())
                    ? Optional.of(TOO_LONG)
                    : Optional.empty();
            default -> Optional.empty();
        };
    }

    private static Optional<String> integer(final String text, final BigInteger min, final BigInteger max) {
        if (INTEGER.matcher(text).matches()) {
            final BigInteger value = new BigInteger(text);
            return value.compareTo(min) < 0 || value.compareTo(max) > 0 ? Optional.of(OUT_OF_RANGE) : Optional.empty();
        }
        return DECIMAL.matcher(text).matches() || !DIGIT.matcher(text).matches() ? Optional.of(INVALID_TEXT)
                : Optional.empty();
    }

    /** PostgreSQL's {@code parse_bool}: a word, a unique prefix of one, or a single {@code 1} or {@code 0}. */
    private static boolean bool(final String text) {
        if (text.isEmpty()) {
            return false;
        }
        return switch (text.charAt(0)) {
            case 't' -> "true".startsWith(text);
            case 'f' -> "false".startsWith(text);
            case 'y' -> "yes".startsWith(text);
            case 'n' -> "no".startsWith(text);
            case 'o' -> text.length() >= 2 && ("on".startsWith(text) || "off".startsWith(text));
            case '1', '0' -> text.length() == 1;
            default -> false;
        };
    }

    private static boolean uuid(final String text) {
        int digits = 0;
        for (final char character : text.toCharArray()) {
            if (Character.digit(character, 16) >= 0) {
                digits++;
            } else if (character != '-' && character != '{' && character != '}') {
                return false;
            }
        }
        return digits == 32;
    }

    /** Whether the characters past the limit are all spaces, which PostgreSQL drops instead of refusing. */
    private static boolean tooLong(final String text, final int limit) {
        if (text.codePointCount(0, text.length()) <= limit) {
            return false;
        }
        return !text.substring(text.offsetByCodePoints(0, limit)).chars().allMatch(character -> character == ' ');
    }

    /** A strict reader of JSON's syntax, which PostgreSQL's {@code json} and {@code jsonb} input share. */
    private static final class Json {
        private final String text;
        private int position;
        private boolean tooDeep;

        Json(final String text) {
            this.text = text;
        }

        boolean valid() {
            final boolean value = value(0);
            skipSpace();
            return this.tooDeep || value && this.position == this.text.length();
        }

        private boolean value(final int depth) {
            if (depth > JSON_DEPTH) {
                this.tooDeep = true;
                return false;
            }
            skipSpace();
            if (this.position >= this.text.length()) {
                return false;
            }
            return switch (this.text.charAt(this.position)) {
                case '{' -> object(depth);
                case '[' -> array(depth);
                case '"' -> string();
                case 't' -> word("true");
                case 'f' -> word("false");
                case 'n' -> word("null");
                default -> number();
            };
        }

        private boolean object(final int depth) {
            this.position++;
            skipSpace();
            if (next('}')) {
                return true;
            }
            do {
                skipSpace();
                if (this.position >= this.text.length() || this.text.charAt(this.position) != '"' || !string()) {
                    return false;
                }
                skipSpace();
                if (!next(':') || !value(depth + 1)) {
                    return false;
                }
                skipSpace();
            } while (next(','));
            return next('}');
        }

        private boolean array(final int depth) {
            this.position++;
            skipSpace();
            if (next(']')) {
                return true;
            }
            do {
                if (!value(depth + 1)) {
                    return false;
                }
                skipSpace();
            } while (next(','));
            return next(']');
        }

        private boolean string() {
            this.position++;
            while (this.position < this.text.length()) {
                final char character = this.text.charAt(this.position++);
                if (character == '"') {
                    return true;
                }
                if (character < 0x20 || character == '\\' && !escape()) {
                    return false;
                }
            }
            return false;
        }

        private boolean escape() {
            if (this.position >= this.text.length()) {
                return false;
            }
            final char escaped = this.text.charAt(this.position++);
            if (escaped != 'u') {
                return "\"\\/bfnrt".indexOf(escaped) >= 0;
            }
            if (this.position + 4 > this.text.length() || !this.text.substring(this.position, this.position + 4)
                    .chars().allMatch(digit -> Character.digit(digit, 16) >= 0)) {
                return false;
            }
            this.position += 4;
            return true;
        }

        private boolean word(final String word) {
            if (this.text.startsWith(word, this.position)) {
                this.position += word.length();
                return true;
            }
            return false;
        }

        private boolean number() {
            final Matcher matcher = JSON_NUMBER.matcher(this.text).region(this.position, this.text.length());
            if (!matcher.lookingAt()) {
                return false;
            }
            this.position = matcher.end();
            return true;
        }

        private boolean next(final char expected) {
            if (this.position < this.text.length() && this.text.charAt(this.position) == expected) {
                this.position++;
                return true;
            }
            return false;
        }

        private void skipSpace() {
            while (this.position < this.text.length() && " \t\n\r".indexOf(this.text.charAt(this.position)) >= 0) {
                this.position++;
            }
        }
    }
}

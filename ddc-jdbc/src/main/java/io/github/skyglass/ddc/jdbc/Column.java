package io.github.skyglass.ddc.jdbc;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.JDBCType;
import java.sql.SQLDataException;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import io.github.skyglass.ddc.errors.ErrorMessage;
import tools.jackson.databind.JsonNode;

/**
 * One column of a result, as the gateway's protocol describes it, and its values as the database's own driver gives
 * them: numbers, text, and booleans are JSON values, times ISO 8601 text, and bytes base64 text.
 *
 * @param name      the column's label
 * @param type      the JDBC type's name, such as {@code NUMERIC}
 * @param typeName  the database's type name, such as {@code numeric}
 * @param precision the precision, or the length of a text
 * @param scale     the scale
 * @param nullable  whether the column may hold {@code NULL}
 */
record Column(String name, JDBCType type, String typeName, int precision, int scale, boolean nullable) {
    private static final java.util.regex.Pattern QUOTED_ELEMENT = java.util.regex.Pattern.compile("[\\s,{}\"\\\\]");

    /**
     * @param column a column of the protocol's {@code columns}
     * @return the column
     */
    static Column of(final JsonNode column) {
        return new Column(column.path("name").asString(""), jdbcType(column.path("type").asString("")),
                column.path("typeName").asString(""), column.path("precision").asInt(0),
                column.path("scale").asInt(0), column.path("nullable").asBoolean(true));
    }

    private static JDBCType jdbcType(final String name) {
        try {
            return JDBCType.valueOf(name);
        } catch (final IllegalArgumentException exception) {
            return JDBCType.OTHER;
        }
    }

    /** @return the Java class {@link #object} returns, as {@code ResultSetMetaData.getColumnClassName} names it */
    String className() {
        return switch (this.type) {
        case INTEGER, SMALLINT, TINYINT -> Integer.class.getName();
        case BIGINT -> Long.class.getName();
        case NUMERIC, DECIMAL -> BigDecimal.class.getName();
        case REAL -> Float.class.getName();
        case FLOAT, DOUBLE -> Double.class.getName();
        case BIT, BOOLEAN -> Boolean.class.getName();
        case DATE -> Date.class.getName();
        case TIME, TIME_WITH_TIMEZONE -> Time.class.getName();
        case TIMESTAMP, TIMESTAMP_WITH_TIMEZONE -> Timestamp.class.getName();
        case BINARY, VARBINARY, LONGVARBINARY, BLOB -> byte[].class.getName();
        case ARRAY -> java.sql.Array.class.getName();
        default -> uuid() ? UUID.class.getName() : String.class.getName();
        };
    }

    private boolean uuid() {
        return "uuid".equals(this.typeName.toLowerCase(Locale.ROOT));
    }

    /** @return whether the column holds signed numbers */
    boolean signed() {
        return switch (this.type) {
        case INTEGER, SMALLINT, TINYINT, BIGINT, NUMERIC, DECIMAL, REAL, FLOAT, DOUBLE -> true;
        default -> false;
        };
    }

    /**
     * @param value a value of this column
     * @return the value {@code getObject} returns
     * @throws SQLException when the value does not fit the column's type
     */
    Object object(final Object value) throws SQLException {
        if (absent(value)) {
            return null;
        }
        return switch (this.type) {
        case INTEGER, SMALLINT, TINYINT -> decimal(value, "int").intValueExact();
        case BIGINT -> decimal(value, "long").longValueExact();
        case NUMERIC, DECIMAL -> decimal(value, "BigDecimal");
        case REAL -> (float) Values.asDouble(value);
        case FLOAT, DOUBLE -> Values.asDouble(value);
        case BIT, BOOLEAN -> Values.asBoolean(value);
        case DATE -> date(value);
        case TIME, TIME_WITH_TIMEZONE -> time(value);
        case TIMESTAMP, TIMESTAMP_WITH_TIMEZONE -> timestamp(value);
        case BINARY, VARBINARY, LONGVARBINARY, BLOB -> bytes(value);
        case ARRAY -> array(value, string(value));
        default -> uuid() ? UUID.fromString(Values.text(value)) : string(value);
        };
    }

    static boolean absent(final Object value) {
        return value == null || value instanceof JsonNode node && (node.isNull() || node.isMissingNode());
    }

    /**
     * @param value a value of this column
     * @return the value {@code getString} returns
     */
    String string(final Object value) {
        if (absent(value)) {
            return null;
        }
        if (value instanceof List<?> elements) {
            return array(elements);
        }
        if (binary()) {
            return hex(value);
        }
        if (value instanceof Boolean bool) {
            return bool.booleanValue() ? "t" : "f";
        }
        if (value instanceof Number number) {
            return switch (this.type) {
            case REAL, FLOAT, DOUBLE -> String.valueOf(number.doubleValue());
            default -> number instanceof BigDecimal decimal ? decimal.toPlainString() : number.toString();
            };
        }
        return switch (this.type) {
        case TIMESTAMP, TIMESTAMP_WITH_TIMEZONE, TIME, TIME_WITH_TIMEZONE -> timeText(Values.text(value));
        default -> Values.text(value);
        };
    }

    /**
     * @param text a time or timestamp as the gateway sends it
     * @return its text as PostgreSQL's driver gives it: a space before the time, no trailing zeros, a timestamp with
     *         a time zone in this JVM's zone, and an offset of whole hours as {@code +01}
     */
    static String timeText(final String text) {
        final boolean timestamp = text.length() > 10 && text.charAt(10) == 'T';
        if (timestamp && text.length() > 16 && hasOffset(text.substring(16))) {
            final java.time.ZonedDateTime local = IsoText.offsetDateTime(text)
                    .atZoneSameInstant(ApplicationZone.zone());
            return withoutTrailingZeros(local.toLocalDateTime().toString().replace('T', ' ')
                    + (local.getSecond() == 0 && local.getNano() == 0 ? ":00" : "")) + offset(local.getOffset());
        }
        if (!timestamp && text.length() > 5 && hasOffset(text.substring(5))) {
            final java.time.OffsetTime time = java.time.OffsetTime.parse(text);
            return withoutTrailingZeros(time.toLocalTime().toString()
                    + (time.getSecond() == 0 && time.getNano() == 0 ? ":00" : "")) + offset(time.getOffset());
        }
        return withoutTrailingZeros(text.replace('T', ' '));
    }

    private static String offset(final java.time.ZoneOffset offset) {
        final int seconds = offset.getTotalSeconds();
        final int hours = Math.abs(seconds) / 3600;
        final int minutes = Math.abs(seconds) / 60 % 60;
        return (seconds < 0 ? "-" : "+") + String.format(java.util.Locale.ROOT, "%02d", hours)
                + (minutes == 0 ? "" : String.format(java.util.Locale.ROOT, ":%02d", minutes));
    }

    /**
     * @param value a value of an array column
     * @param text  its text
     * @return the array {@code getArray} returns
     * @throws SQLException when the value is not an array
     */
    java.sql.Array array(final Object value, final String text) throws SQLException {
        if (absent(value)) {
            return null;
        }
        if (!(value instanceof List<?> elements)) {
            throw conversion(value, "Array");
        }
        return new DdcArray(this.typeName, elements, text);
    }

    /** As the database's own driver writes an array: {@code {1,2,3}}, with text in quotes where it needs them. */
    private String array(final List<?> values) {
        final StringBuilder text = new StringBuilder("{");
        for (final Object value : values) {
            if (text.length() > 1) {
                text.append(',');
            }
            if (absent(value)) {
                text.append("NULL");
            } else if (value instanceof List<?> elements) {
                text.append(array(elements));
            } else if (value instanceof String element) {
                final boolean quoted = element.isEmpty() || QUOTED_ELEMENT.matcher(element).find()
                        || "NULL".equalsIgnoreCase(element);
                text.append(quoted ? '"' + element.replace("\\", "\\\\").replace("\"", "\\\"") + '"' : element);
            } else {
                text.append(string(value));
            }
        }
        return text.append('}').toString();
    }

    BigDecimal decimal(final Object value, final String target) throws SQLException {
        try {
            if (value instanceof Number number) {
                return Values.decimal(number);
            }
            if (value instanceof Boolean bool) {
                return bool.booleanValue() ? BigDecimal.ONE : BigDecimal.ZERO;
            }
            return new BigDecimal(Values.text(value).trim());
        } catch (final NumberFormatException exception) {
            throw conversion(value, target);
        }
    }

    Date date(final Object value) throws SQLException {
        try {
            final String text = Values.text(value);
            return text.length() > 10 ? new Date(timestamp(value).getTime()) : Date.valueOf(LocalDate.parse(text));
        } catch (final DateTimeParseException exception) {
            throw conversion(value, "Date");
        }
    }

    Time time(final Object value) throws SQLException {
        try {
            final String text = Values.text(value);
            if (text.length() > 5 && text.charAt(2) == ':' && hasOffset(text.substring(5))) {
                return new Time(OffsetTime.parse(text).atDate(LocalDate.EPOCH).toInstant().toEpochMilli());
            }
            if (text.length() > 10 && text.charAt(10) == 'T') {
                return new Time(timestamp(value).getTime());
            }
            return Time.valueOf(LocalTime.parse(text));
        } catch (final DateTimeParseException exception) {
            throw conversion(value, "Time");
        }
    }

    Timestamp timestamp(final Object value) throws SQLException {
        try {
            final String text = Values.text(value);
            if (text.length() == 10) {
                return Timestamp.valueOf(LocalDate.parse(text).atStartOfDay());
            }
            if (text.length() > 16 && hasOffset(text.substring(16))) {
                return Timestamp.from(IsoText.offsetDateTime(text).toInstant());
            }
            return Timestamp.valueOf(IsoText.localDateTime(text));
        } catch (final DateTimeParseException exception) {
            throw conversion(value, "Timestamp");
        }
    }

    /**
     * @param text a time or timestamp
     * @return the text without the trailing zeros of its fraction, and without the fraction when it is only zeros
     */
    static String withoutTrailingZeros(final String text) {
        final int point = text.indexOf('.');
        if (point < 0) {
            return text;
        }
        int end = point + 1;
        while (end < text.length() && Character.isDigit(text.charAt(end))) {
            end++;
        }
        int kept = end;
        while (kept > point + 1 && text.charAt(kept - 1) == '0') {
            kept--;
        }
        return text.substring(0, kept == point + 1 ? point : kept) + text.substring(end);
    }

    private static boolean hasOffset(final String tail) {
        return tail.indexOf('+') >= 0 || tail.indexOf('-') >= 0 || tail.indexOf('Z') >= 0;
    }

    byte[] bytes(final Object value) throws SQLException {
        if (!binary()) {
            final String text = string(value);
            return text == null ? null : text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        }
        try {
            return Base64.getDecoder().decode(Values.text(value));
        } catch (final IllegalArgumentException exception) {
            throw conversion(value, "byte[]");
        }
    }

    /**
     * @param value  the value
     * @param target the Java type asked for
     * @return the refusal of a conversion the type does not allow, with SQLSTATE {@code 22003}
     */
    SQLException conversion(final Object value, final String target) {
        return new SQLDataException(ErrorMessage.error("E-JDBC-11")
                .message("The value {{value}} of column {{column}} cannot be read as {{target|uq}}.",
                        Values.text(value), this.name, target)
                .mitigation("Read the column as its type " + this.typeName + " or as text.").toString(), "22003");
    }

    /** As the database writes bytes: {@code \\x} and two hex digits a byte, or the value itself when it is no base64. */
    private static String hex(final Object value) {
        try {
            return "\\x" + java.util.HexFormat.of().formatHex(Base64.getDecoder().decode(Values.text(value)));
        } catch (final IllegalArgumentException exception) {
            return Values.text(value);
        }
    }

    private boolean binary() {
        return this.type == JDBCType.BINARY || this.type == JDBCType.VARBINARY || this.type == JDBCType.LONGVARBINARY
                || this.type == JDBCType.BLOB;
    }
}

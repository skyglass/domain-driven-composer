package io.github.skyglass.ddc.jdbc;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.node.POJONode;

/**
 * The values of a result's rows as plain Java objects, read straight from the answer's text instead of a node per value:
 * {@code null}, {@link Boolean}, {@link String}, {@link Long}, {@link BigInteger}, {@link BigDecimal}, a {@link List} for
 * an array, and the JSON node of anything else; they convert as their JSON nodes would.
 */
final class Values {
    private static final JsonNodeFactory NODES = Json.MAPPER.getNodeFactory();
    private static final String ROWS = "rows";

    /** @param values the rows, each a list of values in column order */
    record Rows(List<List<Object>> values) {
    }

    private Values() {
    }

    /**
     * @param text an answer of the gateway
     * @return its JSON, with the {@code rows} of a result as {@link Rows} instead of nodes
     */
    static JsonNode answer(final String text) {
        try (JsonParser parser = Json.MAPPER.createParser(text)) {
            parser.nextToken();
            return node(parser);
        }
    }

    /**
     * @param rows a result's {@code rows}: {@link Rows}, or an array of arrays of values
     * @return its rows
     */
    static List<List<Object>> rows(final JsonNode rows) {
        if (rows instanceof POJONode plain && plain.getPojo() instanceof Rows read) {
            return read.values();
        }
        final List<List<Object>> values = new ArrayList<>(rows.size());
        for (final JsonNode row : rows) {
            final List<Object> rowValues = new ArrayList<>(row.size());
            row.forEach(value -> rowValues.add(of(value)));
            values.add(rowValues);
        }
        return values;
    }

    /**
     * @param node a JSON value
     * @return the plain value it holds
     */
    static Object of(final JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        if (node.isBoolean()) {
            return node.asBoolean();
        }
        if (node.isString()) {
            return node.asString();
        }
        if (node.isBigDecimal()) {
            return node.decimalValue();
        }
        if (node.isIntegralNumber()) {
            return node.canConvertToLong() ? node.longValue() : node.bigIntegerValue();
        }
        if (node.isNumber()) {
            return node.doubleValue();
        }
        if (node.isArray()) {
            final List<Object> elements = new ArrayList<>(node.size());
            node.forEach(element -> elements.add(of(element)));
            return elements;
        }
        return node;
    }

    /** @return the text of a value, as {@link JsonNode#asString()} gives it */
    static String text(final Object value) {
        if (value instanceof JsonNode node) {
            return node.asString(node.toString());
        }
        return value == null ? "" : value.toString();
    }

    /** @return the value as a decimal, as {@link JsonNode#decimalValue()} gives it */
    static BigDecimal decimal(final Number value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof BigInteger integer) {
            return new BigDecimal(integer);
        }
        if (value instanceof Long || value instanceof Integer || value instanceof Short || value instanceof Byte) {
            return BigDecimal.valueOf(value.longValue());
        }
        return BigDecimal.valueOf(value.doubleValue());
    }

    /** @return the value as a double, as {@link JsonNode#asDouble()} gives it */
    static double asDouble(final Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value == null) {
            return 0;
        }
        if (value instanceof String text) {
            try {
                return new BigDecimal(text.trim()).doubleValue();
            } catch (final NumberFormatException exception) {
                throw new IllegalArgumentException("'" + text + "' is no number", exception);
            }
        }
        throw new IllegalArgumentException("'" + value + "' is no number");
    }

    /** @return the value as a boolean, as {@link JsonNode#asBoolean()} gives it */
    static boolean asBoolean(final Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof String text && ("true".equals(text.trim()) || "false".equals(text.trim()))) {
            return "true".equals(text.trim());
        }
        if (value instanceof Long whole) {
            return whole != 0;
        }
        if (value instanceof BigInteger whole) {
            return whole.signum() != 0;
        }
        throw new IllegalArgumentException("'" + value + "' is no boolean");
    }

    /** @return the value as a whole number, as {@link JsonNode#asLong()} gives it */
    static long asLong(final Object value) {
        if (value == null) {
            return 0;
        }
        if (value instanceof BigInteger whole) {
            return whole.longValueExact();
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            return Long.parseLong(text.trim());
        }
        throw new IllegalArgumentException("'" + value + "' is no whole number");
    }

    private static JsonNode node(final JsonParser parser) {
        return switch (parser.currentToken()) {
            case START_OBJECT -> object(parser);
            case START_ARRAY -> {
                final ArrayNode array = NODES.arrayNode();
                while (parser.nextToken() != JsonToken.END_ARRAY) {
                    array.add(node(parser));
                }
                yield array;
            }
            case VALUE_STRING -> NODES.stringNode(parser.getString());
            case VALUE_NUMBER_INT -> switch (parser.getNumberType()) {
                case INT -> NODES.numberNode(parser.getIntValue());
                case LONG -> NODES.numberNode(parser.getLongValue());
                default -> NODES.numberNode(parser.getBigIntegerValue());
            };
            case VALUE_NUMBER_FLOAT -> NODES.numberNode(parser.getDecimalValue());
            case VALUE_TRUE -> NODES.booleanNode(true);
            case VALUE_FALSE -> NODES.booleanNode(false);
            default -> NODES.nullNode();
        };
    }

    private static ObjectNode object(final JsonParser parser) {
        final ObjectNode object = NODES.objectNode();
        while (parser.nextToken() == JsonToken.PROPERTY_NAME) {
            final String name = parser.currentName();
            if (parser.nextToken() == JsonToken.START_ARRAY && ROWS.equals(name)) {
                object.set(name, NODES.pojoNode(new Rows(rows(parser))));
            } else {
                object.set(name, node(parser));
            }
        }
        return object;
    }

    private static List<List<Object>> rows(final JsonParser parser) {
        final List<List<Object>> rows = new ArrayList<>();
        while (parser.nextToken() == JsonToken.START_ARRAY) {
            final List<Object> row = new ArrayList<>();
            while (parser.nextToken() != JsonToken.END_ARRAY) {
                row.add(value(parser));
            }
            rows.add(row);
        }
        return rows;
    }

    private static Object value(final JsonParser parser) {
        return switch (parser.currentToken()) {
            case VALUE_STRING -> parser.getString();
            case VALUE_NUMBER_INT -> parser.getNumberType() == JsonParser.NumberType.BIG_INTEGER
                    ? parser.getBigIntegerValue() : parser.getLongValue();
            case VALUE_NUMBER_FLOAT -> parser.getDecimalValue();
            case VALUE_TRUE -> Boolean.TRUE;
            case VALUE_FALSE -> Boolean.FALSE;
            case START_ARRAY -> {
                final List<Object> elements = new ArrayList<>();
                while (parser.nextToken() != JsonToken.END_ARRAY) {
                    elements.add(value(parser));
                }
                yield elements;
            }
            case START_OBJECT -> object(parser);
            default -> null;
        };
    }
}

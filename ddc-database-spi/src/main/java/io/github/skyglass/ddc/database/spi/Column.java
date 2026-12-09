package io.github.skyglass.ddc.database.spi;

/**
 * A column of a state table, from a domain field.
 *
 * @param field     the domain field's name, such as {@code overdraftLimit}
 * @param kind      the kind of value it holds
 * @param precision the number of digits of a decimal, otherwise 0
 * @param scale     the digits after the decimal point of a decimal, otherwise 0
 */
public record Column(String field, ValueKind kind, int precision, int scale) {
}

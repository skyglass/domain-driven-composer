package io.github.skyglass.ddc.database.spi;

/** The kinds of value a domain field holds, which every dialect maps to a column type of its own. */
public enum ValueKind {
    /** Text of any length. */
    TEXT,
    /** A whole number. */
    INTEGER,
    /** A decimal number with a fixed precision and scale. */
    DECIMAL,
    /** True or false. */
    BOOLEAN,
    /** A point in time. */
    TIMESTAMP,
    /** A universally unique identifier. */
    UUID,
    /** A JSON document. */
    JSON
}

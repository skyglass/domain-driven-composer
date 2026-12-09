package io.github.skyglass.ddc.database.spi;

/**
 * What a statement does, as far as the gateway routes it (ADR-178).
 */
public enum StatementKind {
    /** a query that changes nothing */
    READ,
    /** a statement that changes rows: {@code INSERT}, {@code UPDATE}, {@code DELETE}, {@code MERGE}, ... */
    WRITE,
    /** a statement that changes a structure: {@code CREATE}, {@code ALTER}, {@code DROP}, {@code TRUNCATE}, ... */
    DDL,
    /** transaction control or a session setting, which names no relation */
    SESSION,
    /** a statement outside the plugin's grammar */
    UNRECOGNIZED
}

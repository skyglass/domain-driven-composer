package io.github.skyglass.ddc.gateway.intake.domain;

/**
 * How a transaction's writes are answered (ADR-150).
 */
public enum WriteMode {
    /** with the database's own answer, once the database applied them */
    SYNCHRONOUS,
    /** once they are durable in the gateway's write log, before the database applies them */
    ASYNCHRONOUS
}

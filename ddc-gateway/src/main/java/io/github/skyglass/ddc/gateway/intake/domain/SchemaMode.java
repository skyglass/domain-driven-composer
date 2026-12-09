package io.github.skyglass.ddc.gateway.intake.domain;

/**
 * How the gateway treats a schema (ADR-173).
 */
public enum SchemaMode {
    /** every statement goes unchanged to the schema's reference database */
    PASS_THROUGH,
    /** writes are buffered by the gateway ({@code buffer-asynchronous-writes-of-a-schema-in-the-gateway}) */
    BUFFERED,
    /** writes are replicated through the transaction log ({@code replicate-a-replicable-schema-to-a-subscriber-database}) */
    REPLICABLE
}

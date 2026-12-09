package io.github.skyglass.ddc.database.spi;

/**
 * The SQL of one database, which a database plugin provides and the composer finds by its name with
 * {@link java.util.ServiceLoader} (ADR-56).
 */
public interface SqlDialect {
    /** @return the plugin's name, as a build chooses it with {@code -Addc.database}, such as {@code postgresql} */
    String name();

    /**
     * The DDL that creates an aggregate's tables: its event table, stream table, state table, idempotency table, and
     * outbox (ADR-70, ADR-71).
     *
     * @param tables the aggregate's tables
     * @return the statements, ready to run as one migration
     */
    String createTables(AggregateTables tables);
}

package io.github.skyglass.ddc.database.spi;

import java.util.Optional;

/**
 * The client's own session on its reference database, as the plugin offers it to the gateway for one of the gateway's
 * statements: what the database says about the session, and work the database's grants decide (ADR-173).
 */
public interface ClientSessionAccess {
    /**
     * @param schema a schema the statement names
     * @return the session's role, whether it is inside a transaction, and whether the role administers the schema
     * @throws IllegalStateException if the database cannot answer
     */
    ClientSessionFacts facts(String schema);

    /**
     * Creates a schema in the client's own session, so the database decides whether the role may.
     *
     * @param schema the schema to create
     * @return the database's refusal, or empty when the schema was created
     */
    Optional<GatewayAnswer.Refused> createSchema(String schema);
}

package net.skycomposer.sgc.gateway;

import java.util.Optional;

import net.skycomposer.sgc.database.spi.GatewayAnswer;
import net.skycomposer.sgc.database.spi.SessionRole;
import net.skycomposer.sgc.database.spi.StatementAnalysis;

/**
 * Decides whether a client's role may make an asynchronous write, from the grant snapshot of its schema (ADR-146). It is
 * shared support: the statement intake calls it, and the access module implements it, so neither depends on the other.
 */
public interface ClientGrants {
    /**
     * @param reference the reference the write goes to
     * @param schema    the schema of its table, as the session resolves it
     * @param role      the role the session runs as
     * @param sql       the write as the client sent it
     * @param analysis  what the grammar found in it
     * @return PostgreSQL's refusal of the write as the snapshot shows it, or why the snapshot cannot decide it; empty
     *         when the role may make it
     */
    Optional<GatewayAnswer.Refused> refusal(String reference, String schema, SessionRole role, String sql,
            StatementAnalysis analysis);
}

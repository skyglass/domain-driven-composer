package net.skycomposer.sgc.database.spi;

import java.util.Set;

/**
 * The client's own session on its reference database, as the plugin offers it to the gateway for one of the gateway's
 * statements: what the database says about the session and the role's privileges (ADR-173).
 */
public interface ClientSessionAccess {
    /**
     * @param schemas the schemas to ask about
     * @return the session's role, whether it is inside a transaction, and which of the schemas exist and the role may
     *         use
     * @throws IllegalStateException if the database cannot answer
     */
    ClientSessionFacts facts(Set<String> schemas);
}

package net.skycomposer.sgc.database.spi;

import java.util.Set;

/**
 * What the client's own session tells the gateway before one of its statements.
 *
 * @param role          the session's role, its {@code current_user}
 * @param inTransaction whether the session is inside a transaction; then nothing else is asked
 * @param usable        the schemas, of those asked about, that exist and that the role may use
 */
public record ClientSessionFacts(String role, boolean inTransaction, Set<String> usable) {
    /** Keeps the schemas as they are. */
    public ClientSessionFacts {
        usable = Set.copyOf(usable);
    }
}

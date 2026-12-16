package net.skycomposer.sgc.gateway.intake.domain;

import java.util.Objects;
import java.util.Set;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * What the client's own session tells the gateway before it lists the declarations.
 *
 * @param role          the session's role
 * @param inTransaction whether the session is inside a transaction
 * @param usable        the schemas, of those asked about, that exist and that the role may use, as the database decides
 */
@ValueObject
public record SessionFacts(String role, boolean inTransaction, Set<String> usable) {
    /** Refuses facts without a role. */
    public SessionFacts {
        Objects.requireNonNull(role, "role");
        usable = Set.copyOf(usable);
    }
}

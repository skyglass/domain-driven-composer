package io.github.skyglass.ddc.gateway.intake.domain;

import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * What the client's own session tells the gateway before a schema declaration.
 *
 * @param role          the session's role
 * @param inTransaction whether the session is inside a transaction
 * @param administers   whether the role administers the schema: its owner, a member of its owner role, or a
 *                      superuser, as the database decides; empty when the schema does not exist
 */
@ValueObject
public record SessionFacts(String role, boolean inTransaction, Optional<Boolean> administers) {
    /** Refuses facts without a role. */
    public SessionFacts {
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(administers, "administers");
    }
}

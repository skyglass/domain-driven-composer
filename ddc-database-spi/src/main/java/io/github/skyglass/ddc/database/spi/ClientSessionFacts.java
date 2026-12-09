package io.github.skyglass.ddc.database.spi;

import java.util.Optional;

/**
 * What the client's own session tells the gateway before one of its statements.
 *
 * @param role          the session's role, its {@code current_user}
 * @param inTransaction whether the session is inside a transaction
 * @param administers   whether the role administers the schema (its owner, a member of its owner role, or a
 *                      superuser); empty when the schema does not exist
 */
public record ClientSessionFacts(String role, boolean inTransaction, Optional<Boolean> administers) {
}

package io.github.skyglass.ddc.gateway.intake.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * A client's session through the gateway, as far as its statements' routes depend on it; the gateway keeps nothing of
 * it beyond the connection.
 *
 * @param reference the reference database the session is connected to
 * @param schema    the session's schema, the first schema of its search path, as the database reports it
 */
@ValueObject
public record ClientSession(String reference, String schema) {
}

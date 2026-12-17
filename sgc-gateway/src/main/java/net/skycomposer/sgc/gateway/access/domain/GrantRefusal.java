package net.skycomposer.sgc.gateway.access.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * Why the grant snapshot refuses an asynchronous write.
 *
 * @param sqlState the SQLSTATE PostgreSQL would answer, or the gateway's own
 * @param message  the message with its error code and mitigation
 */
@ValueObject
public record GrantRefusal(String sqlState, String message) {
}

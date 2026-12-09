package io.github.skyglass.ddc.gateway.intake.domain;

import java.util.Objects;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * A gateway statement the gateway refuses, as the client sees a database's error.
 *
 * @param sqlState the SQLSTATE
 * @param message  the message with the error code and its mitigation
 */
@ValueObject
public record Refusal(String sqlState, String message) {
    /** Refuses a refusal without its SQLSTATE or message. */
    public Refusal {
        Objects.requireNonNull(sqlState, "sqlState");
        Objects.requireNonNull(message, "message");
    }
}

package io.github.skyglass.ddc.database.spi;

import java.util.concurrent.CompletableFuture;

/** The gateway's answer to a password login that the plugin relays to the database unchanged (ADR-145). */
public sealed interface PasswordAdmission {
    /**
     * The login may go on.
     *
     * @param sessionEnd completes with the reason when the gateway ends the session
     */
    record Admitted(CompletableFuture<String> sessionEnd) implements PasswordAdmission {
    }

    /**
     * The gateway refuses the login before it reaches the database, with the answer of a wrong password.
     *
     * @param message the refusal, with its error code and mitigation
     */
    record Refused(String message) implements PasswordAdmission {
    }

    /** @return an admission whose session the gateway does not end */
    static PasswordAdmission admitted() {
        return new Admitted(new CompletableFuture<>());
    }
}

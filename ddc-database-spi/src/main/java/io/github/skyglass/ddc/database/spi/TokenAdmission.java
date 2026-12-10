package io.github.skyglass.ddc.database.spi;

import java.util.concurrent.CompletableFuture;

import io.github.skyglass.ddc.identity.spi.AccessToken;

/** The gateway's answer to a password login of a role that the database lets log in only with a token. */
public sealed interface TokenAdmission {
    /**
     * The login may go on with this token.
     *
     * @param token             the access token to send to the database
     * @param sessionEnd        completes with the error message, code and mitigation included, when the gateway ends
     *                          the session, such as when its token expires; the session cancels it when it ends first
     * @param refusedByDatabase run when the database refuses the token, so the gateway can tell the operator why
     */
    record Admitted(AccessToken token, CompletableFuture<String> sessionEnd, Runnable refusedByDatabase)
            implements TokenAdmission {
    }

    /**
     * The gateway refuses the login before the database sees the token.
     *
     * @param message the error message, with its code and mitigation
     */
    record Refused(String message) implements TokenAdmission {
    }
}

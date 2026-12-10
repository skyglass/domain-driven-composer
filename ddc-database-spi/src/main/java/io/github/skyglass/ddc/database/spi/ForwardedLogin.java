package io.github.skyglass.ddc.database.spi;

import java.util.concurrent.CompletableFuture;

/**
 * The outcome of a forwarded login.
 *
 * @param accepted   whether the database accepted the login
 * @param sessionEnd completes with an error message when the gateway ends the session; it never completes for a login
 *                   whose session the gateway does not end, such as a password login
 */
public record ForwardedLogin(boolean accepted, CompletableFuture<String> sessionEnd) {
    /** @return a refused login */
    public static ForwardedLogin refused() {
        return new ForwardedLogin(false, new CompletableFuture<>());
    }

    /** @return an accepted login whose session the gateway does not end */
    public static ForwardedLogin admitted() {
        return new ForwardedLogin(true, new CompletableFuture<>());
    }
}

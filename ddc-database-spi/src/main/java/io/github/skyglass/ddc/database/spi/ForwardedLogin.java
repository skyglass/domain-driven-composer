package io.github.skyglass.ddc.database.spi;

import java.util.concurrent.CompletableFuture;

/**
 * The outcome of a forwarded login.
 *
 * @param accepted   whether the database accepted the login
 * @param sessionEnd completes with an error message when the gateway ends the session; it never completes for a login
 *                   whose session the gateway does not end, such as a password login
 * @param kind       how the client logged in
 */
public record ForwardedLogin(boolean accepted, CompletableFuture<String> sessionEnd, LoginKind kind) {
    /**
     * @param accepted   whether the database accepted the password login
     * @param sessionEnd completes when the gateway ends the session
     */
    public ForwardedLogin(final boolean accepted, final CompletableFuture<String> sessionEnd) {
        this(accepted, sessionEnd, LoginKind.PASSWORD);
    }

    /** @return a refused password login */
    public static ForwardedLogin refused() {
        return refused(LoginKind.PASSWORD);
    }

    /**
     * @param kind how the client logged in
     * @return a refused login
     */
    public static ForwardedLogin refused(final LoginKind kind) {
        return new ForwardedLogin(false, new CompletableFuture<>(), kind);
    }

    /** @return an accepted login whose session the gateway does not end */
    public static ForwardedLogin admitted() {
        return new ForwardedLogin(true, new CompletableFuture<>());
    }
}

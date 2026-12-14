package io.github.skyglass.ddc.identity.spi;

/** What a password that logs in as a token role is, as the identity provider tells its own tokens apart (ADR-205). */
public enum TokenKind {
    /** An access token, which the gateway forwards to the database. */
    ACCESS_TOKEN,
    /** A refresh token, which the gateway exchanges for the person's own access token. */
    REFRESH_TOKEN,
    /** A refresh token bound to the tool's own key (DPoP), which the gateway cannot renew. */
    BOUND_REFRESH_TOKEN
}

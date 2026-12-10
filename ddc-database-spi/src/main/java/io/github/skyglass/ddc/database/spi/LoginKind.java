package io.github.skyglass.ddc.database.spi;

/** How a client logged in through the protocol, as the plugin sees it. */
public enum LoginKind {
    /** The database checked the client's own password. */
    PASSWORD,
    /** The gateway admitted a token, the client's own or one exchanged for its secret, and forwarded it. */
    TOKEN
}

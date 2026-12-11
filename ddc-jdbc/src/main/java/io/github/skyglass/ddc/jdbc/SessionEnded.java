package io.github.skyglass.ddc.jdbc;

import java.io.IOException;

/** The cause of a command whose session the gateway ended, such as a refused login, with the gateway's SQLSTATE. */
final class SessionEnded extends IOException {
    private static final long serialVersionUID = 1L;
    private final String sqlState;

    /**
     * @param sqlState the SQLSTATE the gateway gave
     * @param text     the gateway's message
     */
    SessionEnded(final String sqlState, final String text) {
        super(text);
        this.sqlState = sqlState;
    }

    /** @return the SQLSTATE the gateway gave */
    String sqlState() {
        return this.sqlState;
    }
}

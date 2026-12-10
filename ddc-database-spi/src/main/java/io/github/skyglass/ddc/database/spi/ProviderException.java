package io.github.skyglass.ddc.database.spi;

import java.io.Serial;

/** The database's refusal, with its own SQLSTATE and message, never rewritten (ADR-151). */
public class ProviderException extends Exception {
    @Serial
    private static final long serialVersionUID = 1L;
    private final String sqlState;

    /**
     * @param sqlState the database's SQLSTATE, or the gateway's when the gateway refused
     * @param message  the database's message
     * @param cause    what the provider caught, or {@code null}
     */
    public ProviderException(final String sqlState, final String message, final Throwable cause) {
        super(message, cause);
        this.sqlState = sqlState == null ? "" : sqlState;
    }

    /** @return the SQLSTATE, empty when the database gave none */
    public String sqlState() {
        return this.sqlState;
    }
}

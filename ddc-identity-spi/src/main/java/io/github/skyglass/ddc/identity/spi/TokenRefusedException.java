package io.github.skyglass.ddc.identity.spi;

import java.io.Serial;

/** The identity provider refused a token or a client, or could not be asked; the message says why, for the operator. */
public final class TokenRefusedException extends Exception {
    @Serial
    private static final long serialVersionUID = 1L;

    /** @param reason why, for the operator's log only, never for the client */
    public TokenRefusedException(final String reason) {
        super(reason);
    }

    /**
     * @param reason why, for the operator's log only
     * @param cause  what failed
     */
    public TokenRefusedException(final String reason, final Throwable cause) {
        super(reason, cause);
    }
}

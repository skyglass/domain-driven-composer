package io.github.skyglass.ddc.identity.spi;

import java.io.Serial;

/** The identity provider cannot be asked now; the question may succeed later. */
public final class IdentityProviderUnavailableException extends Exception {
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * @param reason why, with its error code and mitigation
     * @param cause  the failure
     */
    public IdentityProviderUnavailableException(final String reason, final Throwable cause) {
        super(reason, cause);
    }
}

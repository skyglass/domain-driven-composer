package io.github.skyglass.ddc.identity.spi;

import io.github.skyglass.ddc.errors.ErrorMessage;

/** Issues a client's access token for its ID and secret, the client credentials grant (ADR-61). */
public interface ClientCredentials {
    /**
     * @param clientId the client's ID
     * @param secret   the client's secret
     * @return the client's access token, with the database's scope
     * @throws TokenRefusedException if the identity provider refuses the client or cannot be reached
     */
    IssuedToken tokenFor(String clientId, String secret) throws TokenRefusedException;

    /**
     * Exchanges a person's refresh token for her own access token, the refresh token grant.
     *
     * @param refreshToken the refresh token, of a public client of the identity provider
     * @return the person's access token, and the refresh token for the next renewal
     * @throws TokenRefusedException if the identity provider refuses the refresh token, cannot be reached, or cannot
     *                               refresh tokens at all
     */
    default RefreshedToken refresh(final RefreshToken refreshToken) throws TokenRefusedException {
        throw new TokenRefusedException(ErrorMessage.error("E-IDP-12")
                .message("This identity provider cannot exchange refresh tokens.")
                .mitigation("Log in with an access token instead.").toString());
    }
}

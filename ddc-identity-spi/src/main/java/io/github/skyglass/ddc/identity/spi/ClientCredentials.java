package io.github.skyglass.ddc.identity.spi;

/** Issues a client's access token for its ID and secret, the client credentials grant (ADR-61). */
public interface ClientCredentials {
    /**
     * @param clientId the client's ID
     * @param secret   the client's secret
     * @return the client's access token, with the database's scope
     * @throws TokenRefusedException if the identity provider refuses the client or cannot be reached
     */
    IssuedToken tokenFor(String clientId, String secret) throws TokenRefusedException;
}

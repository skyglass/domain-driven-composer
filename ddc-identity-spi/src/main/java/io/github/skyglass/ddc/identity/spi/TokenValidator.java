package io.github.skyglass.ddc.identity.spi;

/**
 * Checks an access token of the identity provider (ADR-61): its signature, issuer, and expiry. The check can only
 * refuse; what the token's role may do, the database decides (ADR-145).
 */
public interface TokenValidator {
    /**
     * @param token the access token a client gave
     * @return the token's subject and expiry
     * @throws TokenRefusedException if the signature, the issuer, or the expiry is wrong, or the token is no token
     */
    ValidatedToken validate(String token) throws TokenRefusedException;
}

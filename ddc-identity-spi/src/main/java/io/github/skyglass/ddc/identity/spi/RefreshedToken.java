package io.github.skyglass.ddc.identity.spi;

/**
 * An access token that the identity provider issued for a refresh token.
 *
 * @param issued       the person's own access token, with its subject, expiry, and realm roles
 * @param refreshToken the refresh token for the next renewal: a new one when the provider rotates them, else the same
 */
public record RefreshedToken(IssuedToken issued, RefreshToken refreshToken) {
}

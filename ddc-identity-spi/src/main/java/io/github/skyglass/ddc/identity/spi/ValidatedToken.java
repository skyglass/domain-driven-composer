package io.github.skyglass.ddc.identity.spi;

import java.time.Instant;

/**
 * An access token whose signature, issuer, and expiry the identity provider confirmed.
 *
 * @param subject the token's subject
 * @param expiry  when the token expires
 */
public record ValidatedToken(String subject, Instant expiry) {
}

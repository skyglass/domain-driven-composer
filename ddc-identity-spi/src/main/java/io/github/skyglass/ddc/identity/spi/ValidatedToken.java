package io.github.skyglass.ddc.identity.spi;

import java.time.Instant;
import java.util.Set;

/**
 * An access token whose signature, issuer, and expiry the identity provider confirmed.
 *
 * @param subject the token's subject
 * @param expiry  when the token expires
 * @param roles   the identity provider's roles of the subject that the token carries
 */
public record ValidatedToken(String subject, Instant expiry, Set<String> roles) {
    /** Copies the roles. */
    public ValidatedToken {
        roles = Set.copyOf(roles);
    }

    /**
     * @param subject the token's subject
     * @param expiry  when the token expires
     */
    public ValidatedToken(final String subject, final Instant expiry) {
        this(subject, expiry, Set.of());
    }
}

package io.github.skyglass.ddc.identity.spi;

import java.time.Instant;
import java.util.Set;

/**
 * An access token the identity provider issued to a client.
 *
 * @param token   the access token
 * @param subject its subject
 * @param expiry  when it expires
 * @param roles   the identity provider's roles of the subject that the token carries
 */
public record IssuedToken(AccessToken token, String subject, Instant expiry, Set<String> roles) {
    /** Copies the roles. */
    public IssuedToken {
        roles = Set.copyOf(roles);
    }

    /**
     * @param token   the access token
     * @param subject its subject
     * @param expiry  when it expires
     */
    public IssuedToken(final AccessToken token, final String subject, final Instant expiry) {
        this(token, subject, expiry, Set.of());
    }
}

package io.github.skyglass.ddc.identity.spi;

import java.time.Instant;

/**
 * An access token the identity provider issued to a client.
 *
 * @param token   the access token
 * @param subject its subject
 * @param expiry  when it expires
 */
public record IssuedToken(AccessToken token, String subject, Instant expiry) {
}

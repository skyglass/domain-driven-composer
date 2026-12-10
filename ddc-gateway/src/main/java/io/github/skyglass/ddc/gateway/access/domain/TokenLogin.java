package io.github.skyglass.ddc.gateway.access.domain;

import java.time.Duration;
import java.time.Instant;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * A validated token login of one role ({@code dom~token-login~1}): a forwarded token's session ends at the token's
 * expiry, since the database checks the token only at login; a client-secret login is renewable, so its session goes
 * on as long as the gateway gets the client a new token before the expiry.
 *
 * @param subject   the token's subject
 * @param role      the role the client logs in as
 * @param expiry    when the token expires
 * @param renewable whether the gateway can get a new token, which it can for a client secret
 */
@ValueObject
public record TokenLogin(String subject, String role, Instant expiry, boolean renewable) {
    /** How long before the expiry the gateway renews a token, at most. */
    public static final Duration RENEWAL_MARGIN = Duration.ofSeconds(30);

    /**
     * @param now the time now
     * @return when the gateway renews the token: {@link #RENEWAL_MARGIN} before the expiry, or halfway there for a token
     *         that expires sooner, and never before now
     */
    public Instant renewalAt(final Instant now) {
        final Duration left = Duration.between(now, this.expiry);
        if (left.isNegative()) {
            return now;
        }
        final Duration margin = left.dividedBy(2).compareTo(RENEWAL_MARGIN) < 0 ? left.dividedBy(2) : RENEWAL_MARGIN;
        return this.expiry.minus(margin);
    }

}

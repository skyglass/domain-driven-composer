package io.github.skyglass.ddc.identity.spi;

import java.net.URI;
import java.time.Clock;
import java.util.function.Supplier;

import javax.net.ssl.SSLContext;

/**
 * The realm of an identity provider and how the gateway reaches it.
 *
 * @param issuer        the issuer that the realm's tokens name
 * @param realm         the realm's address, as the gateway reaches it
 * @param tls           the TLS that verifies the provider's certificate
 * @param databaseScope the scope that a client's token needs to log into the database (ADR-164)
 * @param clock         the clock that decides a token's expiry
 * @param admission     the client the gateway looks client accounts up with, or {@link AdmissionClient#NONE}
 */
public record IdentityProviderSettings(String issuer, URI realm, SSLContext tls, String databaseScope, Clock clock,
        AdmissionClient admission) {
    /**
     * Settings without a client for account lookups.
     *
     * @param issuer        the issuer that the realm's tokens name
     * @param realm         the realm's address, as the gateway reaches it
     * @param tls           the TLS that verifies the provider's certificate
     * @param databaseScope the scope that a client's token needs to log into the database
     * @param clock         the clock that decides a token's expiry
     */
    public IdentityProviderSettings(final String issuer, final URI realm, final SSLContext tls,
            final String databaseScope, final Clock clock) {
        this(issuer, realm, tls, databaseScope, clock, AdmissionClient.NONE);
    }

    /**
     * The gateway's own client that looks client accounts up, with the least right to read them.
     *
     * @param clientId its client ID
     * @param secret   reads its secret when it is needed, so the settings hold no secret
     */
    public record AdmissionClient(String clientId, Supplier<String> secret) {
        /** No client: account lookups are unavailable. */
        public static final AdmissionClient NONE = new AdmissionClient("", () -> "");

        /** @return whether a client is configured */
        public boolean configured() {
            return !clientId.isBlank();
        }

        @Override
        public String toString() {
            return "AdmissionClient[clientId=" + clientId + "]";
        }
    }
}

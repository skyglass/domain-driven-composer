package io.github.skyglass.ddc.identity.spi;

import java.net.URI;
import java.time.Clock;

import javax.net.ssl.SSLContext;

/**
 * The realm of an identity provider and how the gateway reaches it.
 *
 * @param issuer        the issuer that the realm's tokens name
 * @param realm         the realm's address, as the gateway reaches it
 * @param tls           the TLS that verifies the provider's certificate
 * @param databaseScope the scope that a client's token needs to log into the database (ADR-164)
 * @param clock         the clock that decides a token's expiry
 */
public record IdentityProviderSettings(String issuer, URI realm, SSLContext tls, String databaseScope, Clock clock) {
}

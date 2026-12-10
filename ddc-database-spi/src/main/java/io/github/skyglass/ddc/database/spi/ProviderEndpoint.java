package io.github.skyglass.ddc.database.spi;

import java.time.Duration;
import java.util.Objects;

import javax.net.ssl.SSLContext;

/**
 * Where a provider's database is and how to reach it.
 *
 * @param reference    the reference's address, its name, host, port, and database
 * @param tls          the TLS that verifies the database's certificate and host name ({@code verify-full}, ADR-161)
 * @param loginTimeout how long connecting and the login may take
 */
public record ProviderEndpoint(ReferenceEndpoint reference, SSLContext tls, Duration loginTimeout) {
    /** Checks that every part is there. */
    public ProviderEndpoint {
        Objects.requireNonNull(reference, "reference must not be null");
        Objects.requireNonNull(tls, "tls must not be null");
        Objects.requireNonNull(loginTimeout, "loginTimeout must not be null");
    }
}

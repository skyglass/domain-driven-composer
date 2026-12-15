package net.skycomposer.sgc.gateway.intake.internal.adapter.protocol;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import javax.net.ssl.SSLContext;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import net.skycomposer.sgc.database.spi.ProviderEndpoint;
import net.skycomposer.sgc.database.spi.ReferenceEndpoint;
import net.skycomposer.sgc.gateway.ProtocolTls;
import net.skycomposer.sgc.gateway.SecretReference;
import net.skycomposer.sgc.gateway.SecretStore;
import net.skycomposer.sgc.gateway.intake.application.port.ProviderEndpoints;
import net.skycomposer.sgc.gateway.intake.domain.ReferenceDatabase;

/**
 * The endpoints of the reference databases with the TLS of {@code sgc.gateway.protocol.upstream-trust}, read from its
 * secret reference when a provider first connects (ADR-137), and the protocol's login timeout.
 */
@SecondaryAdapter
@Component
class SecretProviderEndpoints implements ProviderEndpoints {
    private final Supplier<SSLContext> trust;
    private final AtomicReference<SSLContext> tls = new AtomicReference<>();
    private final Duration loginTimeout;

    @Autowired
    SecretProviderEndpoints(final SecretStore secrets,
            @Value("${sgc.gateway.protocol.upstream-trust:}") final String upstreamTrust,
            @Value("${sgc.gateway.protocol.login-timeout:10s}") final Duration loginTimeout) {
        this(() -> ProtocolTls.trusting(secrets.read(SecretReference.parse(upstreamTrust))), loginTimeout);
    }

    /**
     * @param trust        reads the TLS that verifies the reference databases' certificates
     * @param loginTimeout how long connecting and logging in may take
     */
    SecretProviderEndpoints(final Supplier<SSLContext> trust, final Duration loginTimeout) {
        this.trust = trust;
        this.loginTimeout = loginTimeout;
    }

    @Override
    public ProviderEndpoint endpoint(final ReferenceDatabase reference) {
        return new ProviderEndpoint(new ReferenceEndpoint(reference.name(), reference.host(), reference.port(),
                reference.database()), this.tls.updateAndGet(read -> read == null ? this.trust.get() : read),
                this.loginTimeout);
    }
}

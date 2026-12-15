package net.skycomposer.sgc.gateway.intake.internal.adapter.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import javax.net.ssl.SSLContext;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.ProviderEndpoint;
import net.skycomposer.sgc.database.spi.ReferenceEndpoint;
import net.skycomposer.sgc.gateway.intake.domain.ReferenceDatabase;

/** The endpoint a provider opens a reference's session at: its address, the upstream trust, and the login timeout. */
class SecretProviderEndpointsTest {
    @Test
    void readsTheUpstreamTrustOnceOnTheFirstEndpoint() throws NoSuchAlgorithmException {
        final SSLContext tls = SSLContext.getDefault();
        final AtomicInteger reads = new AtomicInteger();
        final SecretProviderEndpoints endpoints = new SecretProviderEndpoints(() -> {
            reads.incrementAndGet();
            return tls;
        }, Duration.ofSeconds(7));
        assertThat(reads).hasValue(0);
        final ProviderEndpoint endpoint = endpoints.endpoint(new ReferenceDatabase("rewind-bank", "db", 5432, "bank",
                "postgresql"));
        endpoints.endpoint(new ReferenceDatabase("other", "db2", 5433, "other", "postgresql"));
        assertThat(endpoint).isEqualTo(new ProviderEndpoint(new ReferenceEndpoint("rewind-bank", "db", 5432, "bank"),
                tls, Duration.ofSeconds(7)));
        assertThat(reads).hasValue(1);
    }

    @Test
    void readsTheUpstreamTrustFromItsSecret() throws Exception {
        final String ca = java.nio.file.Files.readString(net.skycomposer.sgc.testsupport.TestCertificateAuthority
                .shared().caCertificate());
        final net.skycomposer.sgc.gateway.SecretStore secrets = reference -> net.skycomposer.sgc.gateway.Secret
                .of(ca);
        final ProviderEndpoint endpoint = new SecretProviderEndpoints(secrets, "file:/run/secrets/upstream-ca.pem",
                Duration.ofSeconds(10)).endpoint(new ReferenceDatabase("rewind-bank", "db", 5432, "bank",
                        "postgresql"));
        assertThat(endpoint.tls()).isNotNull();
        assertThat(endpoint.loginTimeout()).isEqualTo(Duration.ofSeconds(10));
    }
}

package io.github.skyglass.ddc.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.Socket;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.net.ssl.SSLEngine;
import javax.net.ssl.X509ExtendedTrustManager;

import org.junit.jupiter.api.Test;

/** The driver's trust in the gateway's certificate: the trusted roots, a pinned fingerprint, or no check at all. */
class GatewayTrustTest {
    private static final X509Certificate[] NO_CHAIN = new X509Certificate[0];
    private final List<String> asked = new ArrayList<>();

    @Test
    void asksTheTrustedRootsOnEveryPathOfTheHandshake() throws CertificateException {
        final WebSocketTransport.GatewayTrust trust = new WebSocketTransport.GatewayTrust(new Roots(), Optional.empty());
        trust.checkServerTrusted(NO_CHAIN, "RSA");
        trust.checkServerTrusted(NO_CHAIN, "RSA", (Socket) null);
        trust.checkServerTrusted(NO_CHAIN, "RSA", (SSLEngine) null);
        assertThat(this.asked).containsExactly("server", "server with socket", "server with engine");
        assertThat(trust.getAcceptedIssuers()).isEmpty();
        assertThat(this.asked).endsWith("issuers");
    }

    @Test
    void checksNothingWithSslmodeRequire() throws CertificateException {
        final WebSocketTransport.GatewayTrust trust = new WebSocketTransport.GatewayTrust(null, Optional.empty());
        trust.checkServerTrusted(NO_CHAIN, "RSA");
        trust.checkServerTrusted(NO_CHAIN, "RSA", (Socket) null);
        trust.checkServerTrusted(NO_CHAIN, "RSA", (SSLEngine) null);
        assertThat(trust.getAcceptedIssuers()).isEmpty();
    }

    @Test
    void refusesAChainWithoutThePinnedFingerprint() {
        final WebSocketTransport.GatewayTrust trust = new WebSocketTransport.GatewayTrust(new Roots(),
                Optional.of("AB"));
        assertThatThrownBy(() -> trust.checkServerTrusted(NO_CHAIN, "RSA")).isInstanceOf(CertificateException.class)
                .hasMessageStartingWith("E-JDBC-6");
        assertThat(this.asked).isEmpty();
    }

    @Test
    void acceptsNoClientCertificate() {
        final WebSocketTransport.GatewayTrust trust = new WebSocketTransport.GatewayTrust(new Roots(), Optional.empty());
        assertThatThrownBy(() -> trust.checkClientTrusted(NO_CHAIN, "RSA")).isInstanceOf(CertificateException.class);
        assertThatThrownBy(() -> trust.checkClientTrusted(NO_CHAIN, "RSA", (Socket) null))
                .isInstanceOf(CertificateException.class);
        assertThatThrownBy(() -> trust.checkClientTrusted(NO_CHAIN, "RSA", (SSLEngine) null))
                .isInstanceOf(CertificateException.class);
    }

    /** Trusted roots that record what the driver asked them. */
    private final class Roots extends X509ExtendedTrustManager {
        @Override
        public void checkServerTrusted(final X509Certificate[] chain, final String authType) {
            GatewayTrustTest.this.asked.add("server");
        }

        @Override
        public void checkServerTrusted(final X509Certificate[] chain, final String authType, final Socket socket) {
            GatewayTrustTest.this.asked.add("server with socket");
        }

        @Override
        public void checkServerTrusted(final X509Certificate[] chain, final String authType, final SSLEngine engine) {
            GatewayTrustTest.this.asked.add("server with engine");
        }

        @Override
        public void checkClientTrusted(final X509Certificate[] chain, final String authType) {
            GatewayTrustTest.this.asked.add("client");
        }

        @Override
        public void checkClientTrusted(final X509Certificate[] chain, final String authType, final Socket socket) {
            GatewayTrustTest.this.asked.add("client");
        }

        @Override
        public void checkClientTrusted(final X509Certificate[] chain, final String authType, final SSLEngine engine) {
            GatewayTrustTest.this.asked.add("client");
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            GatewayTrustTest.this.asked.add("issuers");
            return new X509Certificate[0];
        }
    }
}

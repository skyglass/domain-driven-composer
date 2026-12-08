package io.github.skyglass.ddc.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The test environment's certificate authority (ADR-35, ADR-161). */
class TestCertificateAuthorityTest {

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void signsAServerCertificateThatNamesEveryTestHost(@TempDir final Path folder) throws Exception {
        final TestCertificateAuthority authority = TestCertificateAuthority.in(folder.resolve("ca"));
        final X509Certificate ca = certificate(authority.caCertificate());
        final X509Certificate server = certificate(authority.serverCertificate());
        server.verify(ca.getPublicKey());
        assertThat(ca.getBasicConstraints()).isZero();
        assertThat(server.getBasicConstraints()).isEqualTo(-1);
        final List<String> names = server.getSubjectAlternativeNames().stream().map(name -> String.valueOf(name.get(1)))
                .toList();
        assertThat(names).containsAll(TestCertificateAuthority.SERVER_NAMES).contains("127.0.0.1");
        final KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream input = Files.newInputStream(authority.serverKeystore())) {
            store.load(input, TestCertificateAuthority.KEYSTORE_PASSWORD.toCharArray());
        }
        assertThat(store.getCertificate(TestCertificateAuthority.KEYSTORE_ALIAS)).isEqualTo(server);
        assertThat(Files.readString(authority.serverKey())).startsWith("-----BEGIN PRIVATE KEY-----");
    }

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void reusesACurrentAuthorityAndRenewsAnExpiringOne(@TempDir final Path folder) throws Exception {
        final Path directory = folder.resolve("ca");
        final byte[] first = Files.readAllBytes(TestCertificateAuthority.in(directory).caCertificate());
        assertThat(Files.readAllBytes(TestCertificateAuthority.in(directory).caCertificate())).isEqualTo(first);
        Files.writeString(directory.resolve("valid-until"), "2026-01-01T00:00:00Z");
        assertThat(Files.readAllBytes(TestCertificateAuthority.in(directory).caCertificate())).isNotEqualTo(first);
    }

    // [utest -> dsn~shared-test-database-container~1]
    @Test
    void anUntrustedAuthorityDidNotSignTheServer(@TempDir final Path folder) throws Exception {
        final TestCertificateAuthority authority = TestCertificateAuthority.in(folder.resolve("ca"));
        final X509Certificate untrusted = certificate(TestCertificateAuthority.untrusted(folder));
        final X509Certificate server = certificate(authority.serverCertificate());
        assertThatThrownBy(() -> server.verify(untrusted.getPublicKey())).isInstanceOf(Exception.class);
        assertThat(List.of(untrusted.getSubjectX500Principal().getName())).containsExactly("CN=Untrusted Test CA");
    }

    private static X509Certificate certificate(final Path pem) throws Exception {
        try (InputStream input = Files.newInputStream(pem)) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(input);
        }
    }
}

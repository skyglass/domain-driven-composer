package net.skycomposer.sgc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Base64;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.testsupport.TestCertificateAuthority;

class ProtocolTlsTest {
    private static final TestCertificateAuthority AUTHORITY = TestCertificateAuthority.shared();

    // [utest -> dsn~database-certificate-at-the-gateway~1]
    @Test
    void readsTheDatabasesKeyStoreFromItsBase64AndTheCaFromItsPem() throws IOException {
        final Secret keystore = Secret.of(Base64.getMimeEncoder().encodeToString(
                Files.readAllBytes(AUTHORITY.serverKeystore())));

        assertThat(ProtocolTls.server(keystore, Secret.of(AUTHORITY.keystorePassword())).getProtocol()).isEqualTo("TLS");
        assertThat(ProtocolTls.trusting(Secret.of(Files.readString(AUTHORITY.caCertificate()))).getProtocol())
                .isEqualTo("TLS");
    }

    @Test
    void refusesAKeyStoreItCannotRead() {
        assertThatIllegalStateException()
                .isThrownBy(() -> ProtocolTls.server(Secret.of("bm90IGEga2V5IHN0b3Jl"), Secret.of("s3cr3t-value")))
                .withMessageStartingWith("E-SGC-25: The protocol connector's key store cannot be read")
                .withMessageNotContaining("s3cr3t-value");
    }

    @Test
    void refusesCaCertificatesItCannotRead() {
        assertThatIllegalStateException().isThrownBy(() -> ProtocolTls.trusting(Secret.of("not a certificate")))
                .withMessageStartingWith("E-SGC-26:");
    }
}

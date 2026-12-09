package io.github.skyglass.ddc.database.postgresql;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;

/** The TLS of the plugin's unit tests: the shared test authority's server key store, and trust in that authority. */
final class TestTls {
    private TestTls() {
    }

    static SSLContext server() {
        try (InputStream input = Files.newInputStream(TestCertificateAuthority.shared().serverKeystore())) {
            final char[] password = TestCertificateAuthority.shared().keystorePassword().toCharArray();
            final KeyStore store = KeyStore.getInstance("PKCS12");
            store.load(input, password);
            final KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            keys.init(store, password);
            final SSLContext context = SSLContext.getInstance("TLS");
            context.init(keys.getKeyManagers(), null, null);
            return context;
        } catch (final IOException | GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    static SSLContext trusting() {
        try (InputStream input = Files.newInputStream(TestCertificateAuthority.shared().caCertificate())) {
            final KeyStore trusted = KeyStore.getInstance("PKCS12");
            trusted.load(null, null);
            trusted.setCertificateEntry("ca", CertificateFactory.getInstance("X.509").generateCertificate(input));
            final TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trust.init(trusted);
            final SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, trust.getTrustManagers(), null);
            return context;
        } catch (final IOException | GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }
}

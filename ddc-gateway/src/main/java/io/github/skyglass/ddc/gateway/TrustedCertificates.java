package io.github.skyglass.ddc.gateway;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.cert.CertificateFactory;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;

import io.github.skyglass.ddc.errors.ErrorMessage;

/** Builds the TLS that trusts only the CA certificates a setting names, such as those of the reference databases. */
public final class TrustedCertificates {
    private TrustedCertificates() {
    }

    /**
     * @param caCertificates the PEM certificates of the CAs to trust
     * @param setting        the setting they come from, named when they cannot be read
     * @return a TLS context that trusts only them
     */
    public static SSLContext context(final Secret caCertificates, final String setting) {
        try {
            final SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, trustManagers(caCertificates, setting), new SecureRandom());
            return context;
        } catch (final GeneralSecurityException exception) {
            throw unreadable(setting, exception);
        }
    }

    /**
     * @param caCertificates the PEM certificates of the CAs to trust
     * @param setting        the setting they come from, named when they cannot be read
     * @return trust managers that trust only them
     */
    public static TrustManager[] trustManagers(final Secret caCertificates, final String setting) {
        try {
            final KeyStore trusted = KeyStore.getInstance("PKCS12");
            trusted.load(null, null);
            final byte[] pem = caCertificates.use(value -> new String(value).getBytes(StandardCharsets.US_ASCII));
            int index = 0;
            for (final var certificate : CertificateFactory.getInstance("X.509")
                    .generateCertificates(new ByteArrayInputStream(pem))) {
                trusted.setCertificateEntry("ca-" + index++, certificate);
            }
            final TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trust.init(trusted);
            return trust.getTrustManagers();
        } catch (final GeneralSecurityException | IOException exception) {
            throw unreadable(setting, exception);
        }
    }

    private static IllegalStateException unreadable(final String setting, final Exception exception) {
        return new IllegalStateException(ErrorMessage.error("E-DDC-26")
                .message("The CA certificates of {{setting}} cannot be read: {{reason}}.", setting,
                        exception.getClass().getSimpleName())
                .mitigation("Store the PEM certificates of the CA that signed the server's certificate behind "
                        + "the setting.")
                .toString(), exception);
    }
}

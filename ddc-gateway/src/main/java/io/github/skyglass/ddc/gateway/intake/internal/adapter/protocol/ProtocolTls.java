package io.github.skyglass.ddc.gateway.intake.internal.adapter.protocol;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.cert.CertificateFactory;
import java.util.Base64;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.Secret;

/**
 * The protocol connector's TLS in both directions (ADR-161): towards clients the reference database's own key and
 * certificate, from a PKCS12 key store kept base64-encoded behind a secret reference; towards the database the CA that
 * signed its certificate, in PEM.
 */
final class ProtocolTls {
    private ProtocolTls() {
    }

    // [impl -> dsn~database-certificate-at-the-gateway~1]
    static SSLContext server(final Secret keystore, final Secret password) {
        try {
            final KeyStore store = KeyStore.getInstance("PKCS12");
            final byte[] bytes = keystore.use(value -> Base64.getMimeDecoder().decode(new String(value).strip()));
            password.use(value -> {
                load(store, bytes, value);
                return null;
            });
            final KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            password.use(value -> {
                init(keys, store, value);
                return null;
            });
            final SSLContext context = SSLContext.getInstance("TLS");
            context.init(keys.getKeyManagers(), null, new SecureRandom());
            return context;
        } catch (final GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalStateException(ErrorMessage.error("E-GW-25")
                    .message("The protocol connector's key store cannot be read: {{reason}}.",
                            exception.getClass().getSimpleName())
                    .mitigation("Store the reference database's PKCS12 key store base64-encoded behind "
                            + "ddc.gateway.protocol.keystore, and its password behind "
                            + "ddc.gateway.protocol.keystore-password.")
                    .toString(), exception);
        }
    }

    // [impl -> dsn~database-certificate-at-the-gateway~1]
    static SSLContext trusting(final Secret caCertificates) {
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
            final SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, trust.getTrustManagers(), new SecureRandom());
            return context;
        } catch (final GeneralSecurityException | IOException exception) {
            throw new IllegalStateException(ErrorMessage.error("E-GW-26")
                    .message("The CA certificates of ddc.gateway.protocol.upstream-trust cannot be read: {{reason}}.",
                            exception.getClass().getSimpleName())
                    .mitigation("Store the PEM certificates of the CA that signed the reference databases' "
                            + "certificates behind ddc.gateway.protocol.upstream-trust.")
                    .toString(), exception);
        }
    }

    private static void load(final KeyStore store, final byte[] bytes, final char[] password) {
        try {
            store.load(new ByteArrayInputStream(bytes), password);
        } catch (final IOException | GeneralSecurityException exception) {
            throw new IllegalArgumentException(exception);
        }
    }

    private static void init(final KeyManagerFactory keys, final KeyStore store, final char[] password) {
        try {
            keys.init(store, password);
        } catch (final GeneralSecurityException exception) {
            throw new IllegalArgumentException(exception);
        }
    }
}

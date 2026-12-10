package io.github.skyglass.ddc.gateway.intake.internal.adapter.protocol;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.Base64;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.Secret;
import io.github.skyglass.ddc.gateway.TrustedCertificates;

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
        return TrustedCertificates.context(caCertificates, "ddc.gateway.protocol.upstream-trust");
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

package io.github.skyglass.ddc.gateway.intake.internal.adapter.protocol;

import java.lang.System.Logger.Level;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * Warns once per reference database when the protocol connector presents that database's own certificate, and so holds
 * its private key (ADR-182): a compromised instance could then impersonate the database to every client, also those
 * that connect directly. The installation may keep it, so that password clients keep channel binding unchanged; the
 * operator should know the price.
 */
final class DatabaseKeyCheck {
    private final PublicKey presented;
    private final System.Logger log;
    private final Set<String> warned = ConcurrentHashMap.newKeySet();

    /**
     * @param presented the public key of the certificate the connector presents
     * @param log       the operator's log
     */
    DatabaseKeyCheck(final PublicKey presented, final System.Logger log) {
        this.presented = presented;
        this.log = log;
    }

    /**
     * @param reference   the reference's name
     * @param certificate the certificate the reference database presented
     */
    // [impl -> dsn~database-certificate-at-the-gateway~1]
    void check(final String reference, final Certificate certificate) {
        if (this.presented.equals(certificate.getPublicKey()) && this.warned.add(reference)) {
            this.log.log(Level.WARNING, ErrorMessage.warning("W-DDC-45")
                    .message("The protocol connector presents the own certificate of reference {{reference}}, so this "
                            + "instance holds that database's private key; a compromised instance could impersonate "
                            + "the database to every client.", reference)
                    .mitigation("Give the connector a certificate of the gateway's own, and let password clients "
                            + "connect with channel_binding=disable and sslmode=verify-full or log in with tokens; "
                            + "or keep the database's key and rotate it after any suspected compromise.")
                    .toString());
        }
    }
}

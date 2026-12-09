package io.github.skyglass.ddc.database.postgresql;

import java.io.DataInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.time.Duration;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;

import io.github.skyglass.ddc.database.spi.ReferenceEndpoint;
import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * Opens every connection of the plugin to a reference database: with a timeout for connecting and for the login, so
 * a login never hangs on an unreachable database, and over TLS that verifies the database's certificate and host name
 * ({@code verify-full}, ADR-161).
 */
final class ReferenceConnector {
    static final int SSL_REQUEST = 80_877_103;

    private ReferenceConnector() {
    }

    /**
     * @param reference where the database is
     * @param tls       the TLS that verifies its certificate
     * @param timeout   how long connecting and each read of the login may take
     * @return the encrypted connection, its reads still bounded by the timeout until the login ends
     * @throws ReferenceRefusedException with an error code if the database cannot be reached or verified
     */
    // [impl -> dsn~database-certificate-at-the-gateway~1]
    static SSLSocket connect(final ReferenceEndpoint reference, final SSLContext tls, final Duration timeout) {
        final Socket plain = new Socket();
        try {
            plain.connect(new InetSocketAddress(reference.host(), reference.port()), (int) timeout.toMillis());
            plain.setSoTimeout((int) timeout.toMillis());
            plain.getOutputStream().write(ByteBuffer.allocate(8).putInt(8).putInt(SSL_REQUEST).array());
            plain.getOutputStream().flush();
            if (new DataInputStream(plain.getInputStream()).read() != 'S') {
                throw new IOException("The database does not accept TLS.");
            }
            final SSLSocket socket = (SSLSocket) tls.getSocketFactory().createSocket(plain, reference.host(),
                    reference.port(), true);
            final SSLParameters parameters = socket.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(parameters);
            socket.startHandshake();
            return socket;
        } catch (final SSLHandshakeException exception) {
            close(plain);
            throw new ReferenceRefusedException(ErrorMessage.error("E-PG-2")
                    .message("The certificate of reference {{reference}} cannot be verified: {{reason}}.",
                            reference.name(), exception.getMessage())
                    .mitigation("Check that the database's certificate is signed by the CA of "
                            + "ddc.gateway.protocol.upstream-trust and names the host {{host}}.", reference.host())
                    .toString());
        } catch (final IOException exception) {
            close(plain);
            throw new ReferenceRefusedException(ErrorMessage.error("E-PG-3")
                    .message("The reference {{reference}} cannot be reached at {{host}}:{{port}}: {{reason}}.",
                            reference.name(), reference.host(), reference.port(), exception.getMessage())
                    .mitigation("Check that the database runs, accepts TLS, and that its address in "
                            + "ddc.gateway.references.{{reference|uq}}.url is right.", reference.name())
                    .toString());
        }
    }

    private static void close(final Socket socket) {
        try {
            socket.close();
        } catch (final IOException _) {
            // nothing more to release
        }
    }

    /** A reference database the gateway cannot reach or trust; its message has an error code and mitigation. */
    static final class ReferenceRefusedException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        ReferenceRefusedException(final String message) {
            super(message);
        }
    }
}

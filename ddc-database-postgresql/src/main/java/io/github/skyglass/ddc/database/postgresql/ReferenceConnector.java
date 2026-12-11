package io.github.skyglass.ddc.database.postgresql;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.time.Duration;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;

import io.github.skyglass.ddc.database.spi.ProviderEndpoint;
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
            plain.setTcpNoDelay(true);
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

    /**
     * @param endpoint where the database is
     * @param login    wraps the database's input and output for the login
     * @return an unconnected socket that this connector connects when its driver connects it
     */
    static Socket shimSocket(final ProviderEndpoint endpoint,
            final java.util.function.BiFunction<InputStream, OutputStream, InputStream> login) {
        return new ShimSocket(endpoint, login);
    }

    /**
     * The socket PostgreSQL's JDBC driver gets from the login shim (DB-8): unconnected until the driver connects it, and
     * then this connector's TLS connection to the database, so its timeouts and certificate checks are this connector's.
     */
    static final class ShimSocket extends Socket {
        private final ProviderEndpoint endpoint;
        private final java.util.function.BiFunction<InputStream, OutputStream, InputStream> login;
        private SSLSocket database;
        private InputStream input;
        private volatile boolean closed;

        /**
         * @param endpoint where the database is
         * @param login    wraps the database's input and output for the login, such as the shim's answer to OAUTHBEARER
         */
        ShimSocket(final ProviderEndpoint endpoint, final java.util.function.BiFunction<InputStream, OutputStream, InputStream> login) {
            this.endpoint = endpoint;
            this.login = login;
        }

        @Override
        public void connect(final SocketAddress address) throws IOException {
            connect(address, 0);
        }

        @Override
        public void connect(final SocketAddress address, final int timeout) throws IOException {
            try {
                this.database = ReferenceConnector.connect(this.endpoint.reference(), this.endpoint.tls(),
                        this.endpoint.loginTimeout());
            } catch (final ReferenceRefusedException exception) {
                throw new IOException(exception.getMessage(), exception);
            }
            this.input = this.login.apply(this.database.getInputStream(), this.database.getOutputStream());
        }

        @Override
        public InputStream getInputStream() throws IOException {
            return this.input == null ? super.getInputStream() : this.input;
        }

        @Override
        public OutputStream getOutputStream() throws IOException {
            return this.database == null ? super.getOutputStream() : this.database.getOutputStream();
        }

        @Override
        public InetAddress getInetAddress() {
            return this.database == null ? null : this.database.getInetAddress();
        }

        @Override
        public void setSoTimeout(final int timeout) throws java.net.SocketException {
            if (this.database != null) {
                this.database.setSoTimeout(timeout);
            }
        }

        @Override
        public int getSoTimeout() throws java.net.SocketException {
            return this.database == null ? 0 : this.database.getSoTimeout();
        }

        @Override
        public void setTcpNoDelay(final boolean on) throws java.net.SocketException {
            if (this.database != null) {
                this.database.setTcpNoDelay(on);
            }
        }

        @Override
        public void setKeepAlive(final boolean on) throws java.net.SocketException {
            if (this.database != null) {
                this.database.setKeepAlive(on);
            }
        }

        @Override
        public void setReceiveBufferSize(final int size) {
            // the database's connection keeps its own
        }

        @Override
        public void setSendBufferSize(final int size) {
            // the database's connection keeps its own
        }

        @Override
        public boolean isConnected() {
            return this.database != null;
        }

        @Override
        public boolean isClosed() {
            return this.closed;
        }

        @Override
        public void close() throws IOException {
            this.closed = true;
            if (this.database != null) {
                this.database.close();
            }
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

package io.github.skyglass.ddc.gateway.intake.internal.adapter.protocol;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.ByteBuffer;
import java.time.Duration;

import org.eclipse.jetty.io.AbstractConnection;
import org.eclipse.jetty.io.Connection;
import org.eclipse.jetty.io.EndPoint;
import org.eclipse.jetty.server.AbstractConnectionFactory;
import org.eclipse.jetty.server.Connector;
import org.eclipse.jetty.util.BufferUtil;
import org.eclipse.jetty.util.FutureCallback;

import io.github.skyglass.ddc.database.spi.ProtocolSession;
import io.github.skyglass.ddc.database.spi.ProtocolStreams;
import io.github.skyglass.ddc.database.spi.WireProtocolServer;

/**
 * One client session on the protocol's port, after its opening, encrypted or not: the database's plugin serves it on a
 * virtual thread of the connector's pool, with blocking streams over Jetty's endpoint (ADR-57).
 */
final class ProtocolSessionConnection extends AbstractConnection implements Connection.UpgradeTo {
    static final String PROTOCOL = "ddc-protocol-session";
    private static final Logger LOG = System.getLogger(ProtocolSessionConnection.class.getName());
    private static final int BUFFER_SIZE = 16 * 1024;

    private final WireProtocolServer plugin;
    private final ProtocolSession session;
    private final ByteBuffer buffer = BufferUtil.allocate(BUFFER_SIZE);

    private ProtocolSessionConnection(final EndPoint endPoint, final Connector connector,
            final WireProtocolServer plugin, final ProtocolSession session) {
        super(endPoint, connector.getExecutor());
        this.plugin = plugin;
        this.session = session;
    }

    @Override
    public void onUpgradeTo(final ByteBuffer prefilled) {
        BufferUtil.append(this.buffer, prefilled);
    }

    @Override
    public void onOpen() {
        super.onOpen();
        getExecutor().execute(this::serve);
    }

    @Override
    public void onFillable() {
        // the session's thread reads by itself
    }

    // [impl -> dsn~wire-protocol-through-plugin~1]
    private void serve() {
        try (DataInputStream input = new DataInputStream(new Input()); OutputStream output = new Output()) {
            this.plugin.serve(new ProtocolStreams(input, output), getEndPoint().isSecure(), this.session);
        } catch (final IOException | RuntimeException exception) {
            LOG.log(Level.DEBUG, "A protocol session ended with {0}.", exception.getClass().getSimpleName());
        }
    }

    /** What the client sends: it waits for bytes on the session's virtual thread. */
    private final class Input extends InputStream {
        @Override
        public int read() throws IOException {
            final byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
        }

        @Override
        public int available() {
            return ProtocolSessionConnection.this.buffer.remaining();
        }

        @Override
        public int read(final byte[] bytes, final int offset, final int length) throws IOException {
            if (length == 0) {
                return 0;
            }
            final ByteBuffer received = ProtocolSessionConnection.this.buffer;
            while (!received.hasRemaining()) {
                BufferUtil.clear(received);
                final int filled = getEndPoint().fill(received);
                if (filled < 0) {
                    return -1;
                }
                if (filled == 0) {
                    final FutureCallback readable = new FutureCallback();
                    getEndPoint().fillInterested(readable);
                    Callbacks.await(readable);
                }
            }
            final int count = Math.min(length, received.remaining());
            received.get(bytes, offset, count);
            return count;
        }
    }

    /** Where to write to the client: one write at a time, as both directions of the relay may answer it. */
    private final class Output extends OutputStream {
        @Override
        public void write(final int value) throws IOException {
            write(new byte[] { (byte) value }, 0, 1);
        }

        @Override
        public synchronized void write(final byte[] bytes, final int offset, final int length) throws IOException {
            final FutureCallback written = new FutureCallback();
            getEndPoint().write(written, ByteBuffer.wrap(bytes, offset, length));
            Callbacks.await(written);
        }

        /** Closes the client's connection, as closing a socket's stream does, which ends the session's reading too. */
        @Override
        public void close() {
            getEndPoint().close();
        }
    }

    /** Creates each session, the protocol after the opening, and after TLS. */
    static final class Factory extends AbstractConnectionFactory {
        private final WireProtocolServer plugin;
        private final ProtocolSession session;
        private final Duration idleTimeout;

        /**
         * @param plugin      the database's plugin that serves each session
         * @param session     the connector's side of each session
         * @param idleTimeout how long a session may stay idle, set on its own endpoint: Spring Boot sets
         *                    {@code server.jetty.connection-idle-timeout} on every connector of the server
         */
        Factory(final WireProtocolServer plugin, final ProtocolSession session, final Duration idleTimeout) {
            super(PROTOCOL);
            this.plugin = plugin;
            this.session = session;
            this.idleTimeout = idleTimeout;
        }

        @Override
        public Connection newConnection(final Connector connector, final EndPoint endPoint) {
            endPoint.setIdleTimeout(this.idleTimeout.toMillis());
            return configure(new ProtocolSessionConnection(endPoint, connector, this.plugin, this.session),
                    connector, endPoint);
        }
    }
}

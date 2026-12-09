package io.github.skyglass.ddc.gateway.intake.internal.adapter.protocol;

import java.io.IOException;
import java.nio.ByteBuffer;

import org.eclipse.jetty.io.AbstractConnection;
import org.eclipse.jetty.io.Connection;
import org.eclipse.jetty.io.EndPoint;
import org.eclipse.jetty.server.AbstractConnectionFactory;
import org.eclipse.jetty.server.ConnectionFactory;
import org.eclipse.jetty.server.Connector;
import org.eclipse.jetty.util.BufferUtil;
import org.eclipse.jetty.util.FutureCallback;

import io.github.skyglass.ddc.database.spi.ConnectionOpening;
import io.github.skyglass.ddc.database.spi.WireProtocolServer;

/**
 * The first bytes of a connection on the protocol's port: the database's plugin says what they ask for, and the
 * connection answers them, starts TLS with the reference database's certificate, or hands the unencrypted connection
 * to the plugin's session (ADR-57, ADR-161).
 */
final class ProtocolOpeningConnection extends AbstractConnection implements Connection.UpgradeFrom {
    /** The longest opening a protocol needs before it decides, such as PostgreSQL's 8-byte requests. */
    private static final int MAX_OPENING = 64;

    private final Connector connector;
    private final WireProtocolServer protocol;
    private final ConnectionFactory tls;
    private final ConnectionFactory session;
    private final ByteBuffer read = BufferUtil.allocate(MAX_OPENING);

    private ProtocolOpeningConnection(final EndPoint endPoint, final Connector connector,
            final WireProtocolServer protocol, final ConnectionFactory tls, final ConnectionFactory session) {
        super(endPoint, connector.getExecutor());
        this.connector = connector;
        this.protocol = protocol;
        this.tls = tls;
        this.session = session;
    }

    @Override
    public void onOpen() {
        super.onOpen();
        fillInterested();
    }

    @Override
    // [impl -> dsn~wire-protocol-through-plugin~1]
    public void onFillable() {
        try {
            boolean deciding = true;
            while (deciding) {
                final ConnectionOpening opening = this.protocol.open(this.read.asReadOnlyBuffer());
                deciding = switch (opening.step()) {
                    case MORE_BYTES -> readMore();
                    case ANSWER_AND_ASK_AGAIN -> {
                        answer(opening);
                        yield true;
                    }
                    case ANSWER_AND_START_TLS -> {
                        answer(opening);
                        yield upgradeTo(this.tls);
                    }
                    case START_TLS -> upgradeTo(this.tls);
                    case SERVE_UNENCRYPTED -> upgradeTo(this.session);
                };
            }
        } catch (final IOException _) {
            close();
        }
    }

    /** @return whether bytes were read; when none are there yet, it waits for them without a thread */
    private boolean readMore() throws IOException {
        BufferUtil.compact(this.read);
        if (BufferUtil.space(this.read) == 0) {
            close();
            return false;
        }
        final int filled = getEndPoint().fill(this.read);
        if (filled < 0) {
            close();
            return false;
        }
        if (filled == 0) {
            fillInterested();
            return false;
        }
        return true;
    }

    private void answer(final ConnectionOpening opening) throws IOException {
        this.read.position(this.read.position() + opening.consumed());
        final FutureCallback written = new FutureCallback();
        getEndPoint().write(written, ByteBuffer.wrap(opening.answer()));
        Callbacks.await(written);
    }

    /** @return {@code false}: the opening is decided */
    private boolean upgradeTo(final ConnectionFactory next) {
        getEndPoint().upgrade(next.newConnection(this.connector, getEndPoint()));
        return false;
    }

    /** @return the bytes read but not used up, which the next connection reads first */
    @Override
    public ByteBuffer onUpgradeFrom() {
        final byte[] rest = new byte[this.read.remaining()];
        this.read.get(rest);
        return ByteBuffer.wrap(rest);
    }

    /** Creates the opening of each connection, the connector's first protocol. */
    static final class Factory extends AbstractConnectionFactory {
        private final WireProtocolServer protocol;
        private final ConnectionFactory tls;
        private final ConnectionFactory session;

        Factory(final WireProtocolServer protocol, final ConnectionFactory tls, final ConnectionFactory session) {
            super("ddc-protocol-opening");
            this.protocol = protocol;
            this.tls = tls;
            this.session = session;
        }

        @Override
        public Connection newConnection(final Connector connector, final EndPoint endPoint) {
            return configure(new ProtocolOpeningConnection(endPoint, connector, this.protocol, this.tls, this.session),
                    connector, endPoint);
        }
    }
}

package io.github.skyglass.ddc.gateway.bdd.statementintake.connectwiththejdbcdriver.jdbcdriver;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A stand-in of Traefik for the scenarios: one address in front of the gateway instances, which passes each new
 * connection on to the instance its health check would choose, and can drop every open connection, as a network
 * failure would. The TLS of the WebSocket protocol passes through unopened, as with Traefik's TCP router.
 */
final class StandInTraefik implements AutoCloseable {
    private final ServerSocket listener;
    private final List<Socket> open = new CopyOnWriteArrayList<>();
    private volatile int instancePort;

    /** @param instancePort the port of the instance that takes the new connections */
    StandInTraefik(final int instancePort) {
        this.instancePort = instancePort;
        try {
            this.listener = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        Thread.ofVirtual().start(this::accept);
    }

    /** @return the one port in front of the instances */
    int port() {
        return this.listener.getLocalPort();
    }

    /** @param port the port of the instance that takes the new connections from now on */
    void sendTo(final int port) {
        this.instancePort = port;
    }

    /** Drops every open connection, without a close message to either side. */
    void dropAll() {
        for (final Socket socket : this.open) {
            close(socket);
        }
        this.open.clear();
    }

    private void accept() {
        while (!this.listener.isClosed()) {
            try {
                final Socket client = this.listener.accept();
                final Socket instance = new Socket(InetAddress.getLoopbackAddress(), this.instancePort);
                this.open.add(client);
                this.open.add(instance);
                Thread.ofVirtual().start(() -> pump(client, instance));
                Thread.ofVirtual().start(() -> pump(instance, client));
            } catch (final IOException exception) {
                // The stand-in closed, or the instance refused the connection, which the client then sees as dropped.
            }
        }
    }

    private static void pump(final Socket from, final Socket to) {
        final byte[] buffer = new byte[16 * 1024];
        try (InputStream in = from.getInputStream(); OutputStream out = to.getOutputStream()) {
            int read;
            while ((read = in.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
                out.flush();
            }
        } catch (final IOException exception) {
            // One side dropped; the other side is closed below.
        } finally {
            close(from);
            close(to);
        }
    }

    private static void close(final Socket socket) {
        try {
            socket.close();
        } catch (final IOException exception) {
            // Already closed.
        }
    }

    @Override
    public void close() {
        dropAll();
        try {
            this.listener.close();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}

package io.github.skyglass.ddc.database.postgresql;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.Arrays;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;

import io.github.skyglass.ddc.database.spi.ConnectionOpening;
import io.github.skyglass.ddc.database.spi.ProtocolSession;
import io.github.skyglass.ddc.database.spi.ProtocolStreams;
import io.github.skyglass.ddc.database.spi.WireProtocolServer;

/**
 * The gateway's connector in the plugin's tests, on a blocking socket: it follows the plugin's opening of each
 * connection, ends the client's TLS, and hands the streams to the plugin, as the gateway's Jetty connector does.
 */
final class SocketConnector {
    private SocketConnector() {
    }

    static void serve(final WireProtocolServer server, final Socket client, final SSLContext tls,
            final ProtocolSession session) throws IOException {
        byte[] read = new byte[0];
        while (true) {
            final ConnectionOpening opening = server.open(ByteBuffer.wrap(read));
            switch (opening.step()) {
                case MORE_BYTES -> {
                    final int next = client.getInputStream().read();
                    if (next < 0) {
                        return;
                    }
                    read = Arrays.copyOf(read, read.length + 1);
                    read[read.length - 1] = (byte) next;
                }
                case ANSWER_AND_ASK_AGAIN -> {
                    answer(client, opening);
                    read = Arrays.copyOfRange(read, opening.consumed(), read.length);
                }
                case ANSWER_AND_START_TLS -> {
                    answer(client, opening);
                    serveOverTls(server, client, tls, Arrays.copyOfRange(read, opening.consumed(), read.length),
                            session);
                    return;
                }
                case START_TLS -> {
                    serveOverTls(server, client, tls, read, session);
                    return;
                }
                case SERVE_UNENCRYPTED -> {
                    final InputStream input = new SequenceInputStream(new ByteArrayInputStream(read),
                            client.getInputStream());
                    server.serve(new ProtocolStreams(new DataInputStream(input), client.getOutputStream()), false,
                            session);
                    return;
                }
            }
        }
    }

    private static void answer(final Socket client, final ConnectionOpening opening) throws IOException {
        client.getOutputStream().write(opening.answer());
        client.getOutputStream().flush();
    }

    private static void serveOverTls(final WireProtocolServer server, final Socket client, final SSLContext tls,
            final byte[] consumed, final ProtocolSession session) throws IOException {
        try (SSLSocket encrypted = (SSLSocket) tls.getSocketFactory().createSocket(client,
                new ByteArrayInputStream(consumed), true)) {
            encrypted.setUseClientMode(false);
            final SSLParameters parameters = encrypted.getSSLParameters();
            parameters.setApplicationProtocols(server.applicationProtocols().toArray(String[]::new));
            encrypted.setSSLParameters(parameters);
            encrypted.startHandshake();
            server.serve(new ProtocolStreams(new DataInputStream(encrypted.getInputStream()),
                    encrypted.getOutputStream()), true, session);
        }
    }
}

package io.github.skyglass.ddc.gateway.intake.internal.adapter.websocket;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;

import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A client of the gateway's WebSocket protocol for the tests, on the JDK's WebSocket client, as a thin driver would
 * be: it trusts the shared test authority, sends JSON messages, and waits for each answer in order.
 */
public final class NeutralProtocolClient implements AutoCloseable {
    /** How long a test waits for an answer. */
    public static final Duration ANSWER = Duration.ofSeconds(15);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final BlockingQueue<String> received = new LinkedBlockingQueue<>();
    private final CompletableFuture<Closed> closed = new CompletableFuture<>();
    private final WebSocket socket;

    private NeutralProtocolClient(final int port, final Path caCertificate) {
        final HttpClient http = HttpClient.newBuilder().sslContext(trusting(caCertificate)).build();
        this.socket = http.newWebSocketBuilder().connectTimeout(ANSWER)
                .buildAsync(URI.create("wss://localhost:" + port + WebSocketConnector.PATH), new Listener()).join();
    }

    /**
     * @param port the port of a WebSocket instance
     * @return a connected client
     */
    public static NeutralProtocolClient connect(final int port) {
        return connect(port, TestCertificateAuthority.shared().caCertificate());
    }

    /**
     * @param port          the port of a WebSocket instance, or of an entry point in front of it
     * @param caCertificate the authority that issued the instance's certificate
     * @return a connected client
     */
    public static NeutralProtocolClient connect(final int port, final Path caCertificate) {
        return new NeutralProtocolClient(port, caCertificate);
    }

    /**
     * @param message the message's fields
     * @return the next message the gateway sends, the answer of this one when no other is due
     */
    public JsonNode request(final Map<String, Object> message) {
        send(JSON.writeValueAsString(message));
        return next(ANSWER);
    }

    /** @param text a message, sent as it is */
    public void send(final String text) {
        this.socket.sendText(text, true).join();
    }

    /**
     * @param timeout how long to wait
     * @return the next message the gateway sends
     */
    public JsonNode next(final Duration timeout) {
        try {
            final String text = this.received.poll(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (text == null) {
                throw new AssertionError("The gateway sent no message within " + timeout + ".");
            }
            return JSON.readTree(text);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }

    /**
     * @param timeout how long to wait
     * @return how the gateway closed the connection
     */
    public Closed closed(final Duration timeout) {
        try {
            return this.closed.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (final ExecutionException | TimeoutException exception) {
            throw new AssertionError("The gateway did not close the connection within " + timeout + ".", exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }

    /** Drops the connection without a close message, as a crashed client or a broken network would. */
    public void abort() {
        this.socket.abort();
    }

    @Override
    public void close() {
        if (!this.socket.isOutputClosed()) {
            this.socket.sendClose(WebSocket.NORMAL_CLOSURE, "").exceptionally(_ -> null);
        }
        this.socket.abort();
    }

    /**
     * Opens a handshake as a web page's browser would, with its {@code Origin} header, and reads the answer.
     *
     * @param port   the port of a WebSocket instance
     * @param origin the web page's origin
     * @return the HTTP status and body of the answer
     */
    public static Handshake handshake(final int port, final String origin) {
        return handshake(port, origin, TestCertificateAuthority.shared().caCertificate());
    }

    /**
     * @param port          the port of a WebSocket instance, or of an entry point in front of it
     * @param origin        the web page's origin
     * @param caCertificate the authority that issued the instance's certificate
     * @return the HTTP status and body of the answer
     */
    public static Handshake handshake(final int port, final String origin, final Path caCertificate) {
        return upgrade(port, WebSocketConnector.PATH, "Origin: " + origin + "\r\n", caCertificate);
    }

    /**
     * @param port the port of a WebSocket instance
     * @param path the path the handshake asks for
     * @return the HTTP status and body of the answer to a handshake without an origin
     */
    public static Handshake handshakeAt(final int port, final String path) {
        return upgrade(port, path, "", TestCertificateAuthority.shared().caCertificate());
    }

    /**
     * @param port the connector's port
     * @param host the host the request names, which need not be a name of the gateway's certificate
     * @return the gateway's answer to the handshake
     */
    public static Handshake handshakeNaming(final int port, final String host) {
        return upgrade(port, WebSocketConnector.PATH, "", host, TestCertificateAuthority.shared().caCertificate());
    }

    /** @return a fresh handshake key: 16 random bytes in base64, as RFC 6455 asks of every client */
    private static String handshakeKey() {
        final byte[] nonce = new byte[16];
        new java.security.SecureRandom().nextBytes(nonce);
        return java.util.Base64.getEncoder().encodeToString(nonce);
    }

    private static Handshake upgrade(final int port, final String path, final String originHeader,
            final Path caCertificate) {
        return upgrade(port, path, originHeader, "localhost", caCertificate);
    }

    private static Handshake upgrade(final int port, final String path, final String originHeader, final String host,
            final Path caCertificate) {
        try (SSLSocket socket = (SSLSocket) trusting(caCertificate).getSocketFactory().createSocket("localhost",
                port)) {
            socket.setSoTimeout((int) ANSWER.toMillis());
            final OutputStream out = socket.getOutputStream();
            out.write(("GET " + path + " HTTP/1.1\r\nHost: " + host + ":" + port
                    + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: " + handshakeKey() + "\r\n"
                    + "Sec-WebSocket-Version: 13\r\n" + originHeader + "\r\n").getBytes(StandardCharsets.US_ASCII));
            out.flush();
            final String answer = read(socket.getInputStream());
            final int status = Integer.parseInt(answer.substring(answer.indexOf(' ') + 1, answer.indexOf(' ') + 4));
            final int body = answer.indexOf("\r\n\r\n");
            return new Handshake(status, body < 0 ? "" : answer.substring(body + 4));
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** Reads the headers, and a body as long as its {@code Content-Length} says, or nothing after a switch. */
    private static String read(final InputStream in) throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int length = -1;
        while (true) {
            final int next = in.read();
            if (next < 0) {
                break;
            }
            bytes.write(next);
            final String text = bytes.toString(StandardCharsets.ISO_8859_1);
            final int end = text.indexOf("\r\n\r\n");
            if (end >= 0) {
                if (length < 0) {
                    length = contentLength(text.substring(0, end));
                }
                if (bytes.size() >= end + 4 + length) {
                    break;
                }
            }
        }
        return bytes.toString(StandardCharsets.UTF_8);
    }

    private static int contentLength(final String headers) {
        for (final String line : headers.split("\r\n")) {
            if (line.toLowerCase(java.util.Locale.ROOT).startsWith("content-length:")) {
                return Integer.parseInt(line.substring(line.indexOf(':') + 1).trim());
            }
        }
        return 0;
    }

    private static SSLContext trusting(final Path caCertificate) {
        try (InputStream pem = Files.newInputStream(caCertificate)) {
            final KeyStore roots = KeyStore.getInstance(KeyStore.getDefaultType());
            roots.load(null, null);
            roots.setCertificateEntry("ca", CertificateFactory.getInstance("X.509").generateCertificate(pem));
            final TrustManagerFactory trust = TrustManagerFactory.getInstance(
                    TrustManagerFactory.getDefaultAlgorithm());
            trust.init(roots);
            final SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, trust.getTrustManagers(), null);
            return context;
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /**
     * @param status the HTTP status
     * @param body   the body
     */
    public record Handshake(int status, String body) {
    }

    /**
     * @param status the WebSocket close status
     * @param reason the close reason
     */
    public record Closed(int status, String reason) {
    }

    /** Collects whole text messages in order, and the close. */
    private final class Listener implements WebSocket.Listener {
        private final StringBuilder partial = new StringBuilder();

        @Override
        public CompletionStage<?> onText(final WebSocket webSocket, final CharSequence data, final boolean last) {
            this.partial.append(data);
            if (last) {
                NeutralProtocolClient.this.received.add(this.partial.toString());
                this.partial.setLength(0);
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(final WebSocket webSocket, final int statusCode, final String reason) {
            NeutralProtocolClient.this.closed.complete(new Closed(statusCode, reason));
            return null;
        }

        @Override
        public void onError(final WebSocket webSocket, final Throwable error) {
            NeutralProtocolClient.this.closed.complete(new Closed(-1, String.valueOf(error.getMessage())));
        }
    }
}

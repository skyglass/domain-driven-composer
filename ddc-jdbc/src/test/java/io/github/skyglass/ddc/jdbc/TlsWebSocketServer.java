package io.github.skyglass.ddc.jdbc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

import org.eclipse.jetty.server.HttpConfiguration;
import org.eclipse.jetty.server.HttpConnectionFactory;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.SslConnectionFactory;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.util.ssl.SslContextFactory;
import org.eclipse.jetty.websocket.api.Session;
import org.eclipse.jetty.websocket.api.annotations.OnWebSocketMessage;
import org.eclipse.jetty.websocket.api.annotations.WebSocket;
import org.eclipse.jetty.websocket.server.WebSocketUpgradeHandler;
import tools.jackson.databind.JsonNode;

/**
 * A TLS WebSocket server on {@code /ws/v1} that stands in for the gateway (J2): its certificate, for {@code localhost}
 * only, is made with the JDK's keytool, and a script answers each message.
 */
final class TlsWebSocketServer implements AutoCloseable {
    private static final String PASSWORD = "test-only";
    private final Server server;
    private final Path rootCert;
    private final X509Certificate certificate;
    private final List<JsonNode> received = new CopyOnWriteArrayList<>();

    /** The HTTP status that refuses every handshake from now on, or 0 to accept them. */
    private volatile int refusedStatus;

    /** @param status the HTTP status that answers every later handshake instead of an upgrade */
    void refuseHandshakesWith(final int status) {
        this.refusedStatus = status;
    }

    /** @param script called with each message and the session to answer on */
    TlsWebSocketServer(final BiConsumer<JsonNode, Session> script) throws Exception {
        final Keys keys = Keys.shared();
        this.rootCert = keys.rootCert();
        this.certificate = keys.certificate();
        final KeyStore store = keys.store();
        final SslContextFactory.Server tls = new SslContextFactory.Server();
        tls.setKeyStore(store);
        tls.setKeyStorePassword(PASSWORD);
        this.server = new Server();
        final HttpConnectionFactory http = new HttpConnectionFactory(new HttpConfiguration());
        final ServerConnector connector = new ServerConnector(this.server, new SslConnectionFactory(tls,
                http.getProtocol()), http);
        connector.setPort(0);
        this.server.addConnector(connector);
        this.server.setHandler(WebSocketUpgradeHandler.from(this.server, container -> {
            container.setIdleTimeout(Duration.ofSeconds(30));
            container.addMapping(WebSocketTransport.PATH, (request, response, callback) -> {
                if (this.refusedStatus != 0) {
                    Response.writeError(request, response, callback, this.refusedStatus);
                    return null;
                }
                return new Endpoint(script);
            });
        }));
        this.server.start();
    }

    /** The certificate, for {@code localhost} only, and its key, made once per JVM with the JDK's keytool. */
    private record Keys(KeyStore store, Path rootCert, X509Certificate certificate) {
        private static Keys shared;

        static synchronized Keys shared() throws Exception {
            if (shared == null) {
                final Path directory = Files.createTempDirectory("ddc-jdbc-tls");
                final Path keys = directory.resolve("gateway.p12");
                final Path rootCert = directory.resolve("gateway.pem");
                keytool("-genkeypair", "-alias", "gateway", "-keyalg", "EC", "-groupname", "secp256r1", "-dname",
                        "CN=localhost", "-ext", "SAN=dns:localhost", "-validity", "2", "-storetype", "PKCS12",
                        "-keystore", keys.toString(), "-storepass", PASSWORD);
                keytool("-exportcert", "-rfc", "-alias", "gateway", "-keystore", keys.toString(), "-storepass",
                        PASSWORD, "-file", rootCert.toString());
                final X509Certificate certificate;
                try (var input = Files.newInputStream(rootCert)) {
                    certificate = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(input);
                }
                final KeyStore store = KeyStore.getInstance("PKCS12");
                try (var input = Files.newInputStream(keys)) {
                    store.load(input, PASSWORD.toCharArray());
                }
                for (final Path file : List.of(keys, rootCert, directory)) {
                    file.toFile().deleteOnExit();
                }
                shared = new Keys(store, rootCert, certificate);
            }
            return shared;
        }
    }

    private static void keytool(final String... arguments) throws IOException, InterruptedException {
        final List<String> command = new java.util.ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "keytool").toString());
        command.addAll(List.of(arguments));
        final Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        final String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!process.waitFor(60, TimeUnit.SECONDS) || process.exitValue() != 0) {
            throw new IOException("keytool failed: " + output);
        }
    }

    int port() {
        return ((ServerConnector) this.server.getConnectors()[0]).getLocalPort();
    }

    Path rootCert() {
        return this.rootCert;
    }

    String fingerprint() throws Exception {
        return WebSocketTransport.GatewayTrust.sha256(this.certificate);
    }

    List<JsonNode> received() {
        return this.received;
    }

    /** Sends a text message on the session, failing the test's thread when it cannot. */
    static void send(final Session session, final String text) {
        session.sendText(text, org.eclipse.jetty.websocket.api.Callback.NOOP);
    }

    @Override
    public void close() {
        try {
            this.server.stop();
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        } catch (final Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    @WebSocket
    public final class Endpoint {
        private final BiConsumer<JsonNode, Session> script;

        Endpoint(final BiConsumer<JsonNode, Session> script) {
            this.script = script;
        }

        @OnWebSocketMessage
        public void onMessage(final Session session, final String text) {
            final JsonNode message;
            try {
                message = Json.MAPPER.readTree(text);
            } catch (final RuntimeException exception) {
                throw new UncheckedIOException(new IOException(exception));
            }
            TlsWebSocketServer.this.received.add(message);
            this.script.accept(message, session);
        }
    }
}

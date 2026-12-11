package io.github.skyglass.ddc.jdbc;

import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.sql.SQLException;
import java.sql.SQLNonTransientConnectionException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509ExtendedTrustManager;

import io.github.skyglass.ddc.errors.ErrorMessage;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The gateway's protocol over the JDK's own WebSocket client, with TLS. It always reads the gateway's answers, also
 * while it sends, because the gateway stops reading a session's messages while too many answers wait (ADR-186); each
 * answer goes to the oldest command still waiting, as the gateway answers in order.
 */
// [impl -> dsn~jdbc-driver-over-the-gateway-protocol~1]
final class WebSocketTransport implements Transport {
    /** The path of the protocol's version 1. */
    static final String PATH = "/ws/v1";
    private final Object sending = new Object();
    private final WebSocket socket;
    private final Answers answers;

    WebSocketTransport(final WebSocket socket, final Answers answers) {
        this.socket = socket;
        this.answers = answers;
    }

    /**
     * @param settings the connection settings
     * @param address  the gateway instance, one of the URL's hosts
     * @return the open connection to it
     * @throws SQLException when the gateway cannot be reached or its certificate is not trusted
     */
    static WebSocketTransport connect(final ConnectionSettings settings, final ConnectionSettings.Address address)
            throws SQLException {
        final Answers answers = new Answers();
        final Duration timeout = Duration.ofSeconds(Math.max(1, settings.loginTimeoutSeconds()));
        try {
            final HttpClient client = HttpClient.newBuilder().sslContext(tls(settings.tls())).connectTimeout(timeout)
                    .build();
            final WebSocket socket = client.newWebSocketBuilder().connectTimeout(timeout)
                    .buildAsync(URI.create("wss://" + address.host() + ":" + address.port() + PATH), answers)
                    .get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            return new WebSocketTransport(socket, answers);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw unreachable(address, exception);
        } catch (final ExecutionException | TimeoutException | GeneralSecurityException | IOException
                | IllegalArgumentException exception) {
            throw unreachable(address, exception);
        }
    }

    private static SQLException unreachable(final ConnectionSettings.Address address, final Exception cause) {
        return new SQLNonTransientConnectionException(ErrorMessage.error("E-JDBC-4")
                .message("The driver cannot connect to the gateway at {{address|uq}}: {{cause|uq}}.", address,
                        reason(cause))
                .mitigation("Check the host, the port of the gateway's WebSocket protocol, and that the gateway's "
                        + "certificate is trusted (sslrootcert, sslfingerprint, or sslmode).")
                .toString(), "08001", cause);
    }

    private static String reason(final Throwable failure) {
        final Throwable cause = failure instanceof ExecutionException && failure.getCause() != null
                ? failure.getCause() : failure;
        if (cause instanceof WebSocketHandshakeException refused) {
            return "the gateway answered the handshake with HTTP status " + refused.getResponse().statusCode();
        }
        for (Throwable next = cause; next != null; next = next.getCause()) {
            if (next instanceof UnresolvedAddressException) {
                return "the host name cannot be resolved";
            }
            if (next.getMessage() != null) {
                return next.getMessage();
            }
        }
        return cause == null ? "no cause given" : cause.getClass().getSimpleName();
    }

    /**
     * @param tls how the gateway's certificate is checked
     * @return the TLS context
     * @throws GeneralSecurityException when the trust cannot be built
     * @throws IOException              when the root certificate cannot be read
     */
    static SSLContext tls(final ConnectionSettings.TlsSettings tls) throws GeneralSecurityException, IOException {
        if (tls.verify() && tls.rootCert().isEmpty() && tls.fingerprint().isEmpty()) {
            return SSLContext.getDefault();
        }
        final SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, new TrustManager[] { new GatewayTrust(tls.verify() ? trusted(tls.rootCert()) : null,
                tls.fingerprint().map(value -> value.replace(":", "").toUpperCase(Locale.ROOT))) }, new SecureRandom());
        return context;
    }

    private static X509ExtendedTrustManager trusted(final Optional<String> rootCert)
            throws GeneralSecurityException, IOException {
        final TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        if (rootCert.isEmpty()) {
            factory.init((KeyStore) null);
        } else {
            final KeyStore store = KeyStore.getInstance(KeyStore.getDefaultType());
            store.load(null, null);
            try (InputStream input = Files.newInputStream(Path.of(rootCert.get()))) {
                int index = 0;
                for (final Certificate certificate : CertificateFactory.getInstance("X.509").generateCertificates(input)) {
                    store.setCertificateEntry("root-" + index++, certificate);
                }
            }
            factory.init(store);
        }
        for (final TrustManager manager : factory.getTrustManagers()) {
            if (manager instanceof X509ExtendedTrustManager extended) {
                return extended;
            }
        }
        throw new GeneralSecurityException("No X.509 trust manager is available.");
    }

    @Override
    public CompletableFuture<JsonNode> send(final ObjectNode command) {
        final String text = command.toString();
        synchronized (this.sending) {
            final CompletableFuture<JsonNode> answer = this.answers.expect();
            if (!answer.isDone()) {
                try {
                    this.socket.sendText(text, true).get();
                } catch (final InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    answer.completeExceptionally(new NotSent(exception));
                    this.answers.lose(exception);
                } catch (final ExecutionException | RuntimeException exception) {
                    answer.completeExceptionally(new NotSent(exception));
                    this.answers.lose(exception);
                }
            }
            return answer;
        }
    }

    @Override
    public boolean isOpen() {
        return !this.socket.isOutputClosed() && !this.socket.isInputClosed() && !this.answers.isClosed();
    }

    @Override
    public void close() {
        if (!this.socket.isOutputClosed()) {
            this.socket.sendClose(WebSocket.NORMAL_CLOSURE, "").orTimeout(2, TimeUnit.SECONDS)
                    .exceptionally(failure -> null);
        }
        this.socket.abort();
        this.answers.lose(new IOException("The connection was closed."));
    }

    /**
     * @param cause what ended the connection
     * @return the error of a connection that was lost, with SQLSTATE {@code 08006}
     */
    static SQLException lost(final Throwable cause) {
        return new SQLNonTransientConnectionException(ErrorMessage.error("E-JDBC-5")
                .message("The connection to the gateway was lost: {{cause|uq}}.", String.valueOf(cause.getMessage()))
                .mitigation("Connect again; a transaction in progress was rolled back.").toString(), "08006", cause);
    }

    /** Collects each text message and hands it to the oldest command still waiting for its answer. */
    static final class Answers implements WebSocket.Listener {
        private final ArrayDeque<CompletableFuture<JsonNode>> waiting = new ArrayDeque<>();
        private final StringBuilder text = new StringBuilder();
        private Throwable closed;

        synchronized CompletableFuture<JsonNode> expect() {
            final CompletableFuture<JsonNode> answer = new CompletableFuture<>();
            if (this.closed != null) {
                answer.completeExceptionally(new NotSent(this.closed));
            } else {
                this.waiting.add(answer);
            }
            return answer;
        }

        synchronized boolean isClosed() {
            return this.closed != null;
        }

        synchronized void lose(final Throwable cause) {
            if (this.closed == null) {
                this.closed = cause;
            }
            while (!this.waiting.isEmpty()) {
                this.waiting.poll().completeExceptionally(this.closed);
            }
        }

        @Override
        public void onOpen(final WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(final WebSocket webSocket, final CharSequence data, final boolean last) {
            synchronized (this) {
                this.text.append(data);
                if (last) {
                    final String message = this.text.toString();
                    this.text.setLength(0);
                    answer(message);
                }
            }
            webSocket.request(1);
            return null;
        }

        private void answer(final String message) {
            final JsonNode answer;
            try {
                answer = Json.MAPPER.readTree(message);
            } catch (final RuntimeException exception) {
                lose(exception);
                return;
            }
            if ("sessionEnded".equals(answer.path("event").asString(""))) {
                lose(new SessionEnded(answer.path("exception").path("sqlState").asString("08006"),
                        answer.path("exception").path("text").asString("The gateway ended the session.")));
                return;
            }
            final CompletableFuture<JsonNode> next = this.waiting.poll();
            if (next != null) {
                next.complete(answer);
            }
        }

        @Override
        public CompletionStage<?> onClose(final WebSocket webSocket, final int statusCode, final String reason) {
            lose(new IOException("The gateway closed the connection with the status " + statusCode
                    + (reason == null || reason.isEmpty() ? "" : " and the reason " + reason) + "."));
            return null;
        }

        @Override
        public void onError(final WebSocket webSocket, final Throwable error) {
            lose(error);
        }
    }

    /**
     * Trusts the gateway's certificate by the trusted roots, by its pinned fingerprint, or, with {@code sslmode=require},
     * without a check.
     */
    static final class GatewayTrust extends X509ExtendedTrustManager {
        private final X509ExtendedTrustManager roots;
        private final Optional<String> fingerprint;

        GatewayTrust(final X509ExtendedTrustManager roots, final Optional<String> fingerprint) {
            this.roots = roots;
            this.fingerprint = fingerprint;
        }

        private boolean pinned(final X509Certificate[] chain) throws CertificateException {
            if (this.fingerprint.isEmpty()) {
                return false;
            }
            if (chain == null || chain.length == 0 || !this.fingerprint.get().equals(sha256(chain[0]))) {
                throw new CertificateException(ErrorMessage.error("E-JDBC-6")
                        .message("The gateway's certificate does not have the pinned fingerprint.")
                        .mitigation("Check sslfingerprint against the gateway's certificate.").toString());
            }
            return true;
        }

        @Override
        public void checkServerTrusted(final X509Certificate[] chain, final String authType)
                throws CertificateException {
            if (!pinned(chain) && this.roots != null) {
                this.roots.checkServerTrusted(chain, authType);
            }
        }

        @Override
        public void checkServerTrusted(final X509Certificate[] chain, final String authType, final Socket socket)
                throws CertificateException {
            if (!pinned(chain) && this.roots != null) {
                this.roots.checkServerTrusted(chain, authType, socket);
            }
        }

        @Override
        public void checkServerTrusted(final X509Certificate[] chain, final String authType, final SSLEngine engine)
                throws CertificateException {
            if (!pinned(chain) && this.roots != null) {
                this.roots.checkServerTrusted(chain, authType, engine);
            }
        }

        @Override
        public void checkClientTrusted(final X509Certificate[] chain, final String authType)
                throws CertificateException {
            throw new CertificateException("The driver accepts no client certificates.");
        }

        @Override
        public void checkClientTrusted(final X509Certificate[] chain, final String authType, final Socket socket)
                throws CertificateException {
            checkClientTrusted(chain, authType);
        }

        @Override
        public void checkClientTrusted(final X509Certificate[] chain, final String authType, final SSLEngine engine)
                throws CertificateException {
            checkClientTrusted(chain, authType);
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return this.roots == null ? new X509Certificate[0] : this.roots.getAcceptedIssuers();
        }

        static String sha256(final X509Certificate certificate) throws CertificateException {
            try {
                return HexFormat.of().withUpperCase()
                        .formatHex(MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded()));
            } catch (final GeneralSecurityException exception) {
                throw new CertificateException(exception);
            }
        }
    }
}

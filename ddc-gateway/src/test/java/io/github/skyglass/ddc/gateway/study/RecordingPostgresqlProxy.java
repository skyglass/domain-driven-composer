package io.github.skyglass.ddc.gateway.study;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * A proxy for the driver probe that stands where the gateway will stand: it terminates the driver's TLS with its own
 * self-signed certificate, after an {@code SSLRequest} or directly with the ALPN protocol {@code postgresql}, opens its
 * own connection to PostgreSQL, over TLS or in plain text, and records the plain bytes of both directions. In the
 * verified mode it verifies PostgreSQL's certificate against a CA and an expected host name, as the gateway must
 * (ADR-161).
 */
final class RecordingPostgresqlProxy implements AutoCloseable {
    static final int SSL_REQUEST = 80_877_103;
    static final int CANCEL_REQUEST = 80_877_102;
    static final int GSSENC_REQUEST = 80_877_104;

    private static final String PASSWORD = "driver-protocol-probe";

    private final String upstreamHost;
    private final int upstreamPort;
    private final boolean upstreamTls;
    private final String upstreamName;
    private final boolean upstreamVerified;
    private final ServerSocket server;
    private final SSLContext serverTls;
    private final SSLContext upstreamContext;
    private final String certificatePem;
    private final List<Recording> recordings = new CopyOnWriteArrayList<>();
    private final List<Socket> open = new CopyOnWriteArrayList<>();
    private volatile String label = "unlabelled";

    private RecordingPostgresqlProxy(final String upstreamHost, final int upstreamPort, final boolean upstreamTls,
            final ServerSocket server, final SSLContext serverTls, final String certificatePem,
            final Verification verification) throws GeneralSecurityException, IOException {
        this.upstreamHost = upstreamHost;
        this.upstreamPort = upstreamPort;
        this.upstreamTls = upstreamTls;
        this.server = server;
        this.serverTls = serverTls;
        this.upstreamVerified = verification != null;
        this.upstreamName = verification == null ? upstreamHost : verification.expectedHost();
        this.upstreamContext = verification == null ? trustAll() : trusting(verification.caCertificate());
        this.certificatePem = certificatePem;
    }

    /**
     * How the proxy verifies PostgreSQL's certificate (ADR-161).
     *
     * @param caCertificate the PEM file of the CA that signed PostgreSQL's certificate
     * @param expectedHost  the host name the certificate must name
     */
    record Verification(Path caCertificate, String expectedHost) {
    }

    /**
     * @param upstreamHost PostgreSQL's host
     * @param upstreamPort PostgreSQL's port
     * @param upstreamTls  whether the proxy talks TLS to PostgreSQL
     * @param directory    where the proxy's keystore is created
     * @return a started proxy, listening on every interface on a free port
     */
    static RecordingPostgresqlProxy start(final String upstreamHost, final int upstreamPort, final boolean upstreamTls,
            final Path directory) throws IOException, GeneralSecurityException, InterruptedException {
        return start(upstreamHost, upstreamPort, upstreamTls, createKeystore(directory, upstreamTls ? "tls" : "plain"),
                PASSWORD);
    }

    /**
     * @param upstreamHost PostgreSQL's host
     * @param upstreamPort PostgreSQL's port
     * @param keystore     a PKCS12 keystore whose key and certificate, under the alias {@code proxy}, the proxy presents
     *                     to the drivers, such as PostgreSQL's own; the proxy talks TLS to PostgreSQL
     * @param password     the keystore's password
     * @return a started proxy, listening on every interface on a free port
     */
    static RecordingPostgresqlProxy start(final String upstreamHost, final int upstreamPort, final Path keystore,
            final String password, final Verification verification) throws IOException, GeneralSecurityException {
        return start(upstreamHost, upstreamPort, true, keystore, password, verification);
    }

    private static RecordingPostgresqlProxy start(final String upstreamHost, final int upstreamPort,
            final boolean upstreamTls, final Path keystore, final String password)
            throws IOException, GeneralSecurityException {
        return start(upstreamHost, upstreamPort, upstreamTls, keystore, password, null);
    }

    private static RecordingPostgresqlProxy start(final String upstreamHost, final int upstreamPort,
            final boolean upstreamTls, final Path keystore, final String password, final Verification verification)
            throws IOException, GeneralSecurityException {
        final KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream input = Files.newInputStream(keystore)) {
            store.load(input, password.toCharArray());
        }
        final KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(store, password.toCharArray());
        final SSLContext serverTls = SSLContext.getInstance("TLS");
        serverTls.init(keys.getKeyManagers(), null, new SecureRandom());
        final X509Certificate certificate = (X509Certificate) store.getCertificate(store.aliases().nextElement());
        final String pem = "-----BEGIN CERTIFICATE-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(
                        certificate.getEncoded())
                + "\n-----END CERTIFICATE-----\n";
        final ServerSocket server = new ServerSocket(0, 50, InetAddress.getByName("0.0.0.0"));
        final RecordingPostgresqlProxy proxy = new RecordingPostgresqlProxy(upstreamHost, upstreamPort, upstreamTls,
                server, serverTls, pem, verification);
        Thread.ofVirtual().name("probe-proxy-accept").start(proxy::accept);
        return proxy;
    }

    int port() {
        return this.server.getLocalPort();
    }

    /** @return the proxy's certificate in PEM, which a driver trusts as its root for {@code verify-full} */
    String certificatePem() {
        return this.certificatePem;
    }

    /** @param label the name the next connections are recorded under, such as the driver that opens them */
    void label(final String label) {
        this.label = label;
    }

    /** Ends every open connection, as a gateway instance that stops would. */
    void dropConnections() {
        for (final Socket socket : this.open) {
            closeQuietly(socket);
        }
        this.open.clear();
    }

    List<Recording> recordings(final String label) {
        final List<Recording> result = new ArrayList<>();
        for (final Recording recording : this.recordings) {
            if (recording.label().equals(label)) {
                result.add(recording);
            }
        }
        return result;
    }

    private void accept() {
        while (!this.server.isClosed()) {
            try {
                final Socket client = this.server.accept();
                final Recording recording = new Recording(this.label, this.recordings.size() + 1);
                this.recordings.add(recording);
                Thread.ofVirtual().name("probe-proxy-" + recording.number()).start(() -> relay(client, recording));
            } catch (final IOException _) {
                return;
            }
        }
    }

    /**
     * A connection starts with a TLS handshake (direct TLS, first byte 0x16) or with an 8-byte request: an
     * {@code SSLRequest}, which the proxy accepts with {@code S}; a {@code GSSENCRequest}, which it refuses with
     * {@code N}; a {@code CancelRequest}; or a startup message without TLS.
     */
    private void relay(final Socket accepted, final Recording recording) {
        Socket client = accepted;
        try {
            this.open.add(accepted);
            final InputStream input = accepted.getInputStream();
            final int first = input.read();
            if (first < 0) {
                recording.failure("closed before sending anything");
                closeQuietly(accepted);
                return;
            }
            byte[] pending = new byte[0];
            if (first == 0x16) {
                client = terminateTls(accepted, new byte[] { (byte) first }, recording, "direct TLS");
            } else {
                final byte[] header = new byte[8];
                header[0] = (byte) first;
                new DataInputStream(input).readFully(header, 1, 7);
                int code = ByteBuffer.wrap(header, 4, 4).getInt();
                while (code == GSSENC_REQUEST) {
                    recording.note("GSSENCRequest refused");
                    accepted.getOutputStream().write('N');
                    new DataInputStream(input).readFully(header);
                    code = ByteBuffer.wrap(header, 4, 4).getInt();
                }
                if (code == SSL_REQUEST) {
                    accepted.getOutputStream().write('S');
                    accepted.getOutputStream().flush();
                    client = terminateTls(accepted, new byte[0], recording, "SSLRequest");
                } else {
                    recording.clientTls("none");
                    pending = header;
                }
            }
            final Socket upstream = connectUpstream(recording);
            if (pending.length > 0) {
                synchronized (recording.fromClient()) {
                    recording.fromClient().write(pending);
                }
                upstream.getOutputStream().write(pending);
            }
            this.open.add(client);
            this.open.add(upstream);
            final Socket from = client;
            final Thread toServer = Thread.ofVirtual()
                    .start(() -> pump(from, upstream, recording.fromClient(), from, upstream));
            pump(upstream, from, recording.fromServer(), from, upstream);
            toServer.join();
        } catch (final IOException exception) {
            recording.failure(exception.getClass().getSimpleName() + ": " + exception.getMessage());
            closeQuietly(client);
            closeQuietly(accepted);
        } catch (final InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }

    private Socket terminateTls(final Socket accepted, final byte[] consumed, final Recording recording,
            final String how) throws IOException {
        final SSLSocket tls = (SSLSocket) this.serverTls.getSocketFactory().createSocket(accepted,
                new ByteArrayInputStream(consumed), true);
        tls.setUseClientMode(false);
        final SSLParameters parameters = tls.getSSLParameters();
        parameters.setApplicationProtocols(new String[] { "postgresql" });
        tls.setSSLParameters(parameters);
        try {
            tls.startHandshake();
        } catch (final IOException exception) {
            recording.clientTls(how + ", refused by the driver: " + exception.getMessage());
            throw exception;
        }
        final String alpn = tls.getApplicationProtocol();
        recording.clientTls(how + (alpn == null || alpn.isEmpty() ? "" : ", ALPN " + alpn));
        return tls;
    }

    private Socket connectUpstream(final Recording recording) throws IOException {
        final Socket plain = new Socket(this.upstreamHost, this.upstreamPort);
        if (!this.upstreamTls) {
            recording.upstreamTls(false);
            return plain;
        }
        final OutputStream output = plain.getOutputStream();
        output.write(ByteBuffer.allocate(8).putInt(8).putInt(SSL_REQUEST).array());
        output.flush();
        if (plain.getInputStream().read() != 'S') {
            throw new IOException("PostgreSQL refused TLS to the proxy.");
        }
        final SSLSocket tls = (SSLSocket) this.upstreamContext.getSocketFactory().createSocket(plain,
                this.upstreamName, this.upstreamPort, true);
        if (this.upstreamVerified) {
            final SSLParameters parameters = tls.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            tls.setSSLParameters(parameters);
        }
        try {
            tls.startHandshake();
        } catch (final IOException exception) {
            recording.note("PostgreSQL's certificate refused: " + exception.getMessage());
            throw exception;
        }
        recording.upstreamTls(true);
        return tls;
    }

    private static void pump(final Socket from, final Socket to, final ByteArrayOutputStream recorded,
            final Socket client, final Socket upstream) {
        final byte[] buffer = new byte[16384];
        try (InputStream input = from.getInputStream(); OutputStream output = to.getOutputStream()) {
            int read;
            while ((read = input.read(buffer)) >= 0) {
                synchronized (recorded) {
                    recorded.write(buffer, 0, read);
                }
                output.write(buffer, 0, read);
                output.flush();
            }
        } catch (final IOException _) {
            // The other side closed the connection, or the probe dropped it.
        } finally {
            closeQuietly(client);
            closeQuietly(upstream);
        }
    }

    private static Path createKeystore(final Path directory, final String name)
            throws IOException, InterruptedException {
        final Path keystore = directory.resolve("driver-protocol-proxy-" + name + ".p12");
        Files.deleteIfExists(keystore);
        final Path keytool = Path.of(System.getProperty("java.home"), "bin", "keytool");
        final Process process = new ProcessBuilder(keytool.toString(), "-genkeypair", "-alias", "proxy", "-keyalg",
                "RSA", "-keysize", "2048", "-validity", "1", "-dname", "CN=localhost", "-ext",
                "SAN=dns:localhost,dns:host.testcontainers.internal,ip:127.0.0.1", "-ext", "BC:c=ca:true",
                "-storetype", "PKCS12", "-keystore", keystore.toString(), "-storepass", PASSWORD, "-keypass", PASSWORD,
                "-noprompt").redirectErrorStream(true).start();
        process.getInputStream().transferTo(OutputStream.nullOutputStream());
        if (process.waitFor() != 0) {
            throw new IOException("The JDK keytool could not create the proxy's certificate.");
        }
        return keystore;
    }

    /** The probe's PostgreSQL signs with the image's self-signed certificate; the probe proxy accepts it. */
    private static SSLContext trusting(final Path caCertificate) throws GeneralSecurityException, IOException {
        final KeyStore trusted = KeyStore.getInstance("PKCS12");
        trusted.load(null, null);
        try (InputStream input = Files.newInputStream(caCertificate)) {
            trusted.setCertificateEntry("ca", java.security.cert.CertificateFactory.getInstance("X.509")
                    .generateCertificate(input));
        }
        final javax.net.ssl.TrustManagerFactory trust = javax.net.ssl.TrustManagerFactory.getInstance(
                javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm());
        trust.init(trusted);
        final SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, trust.getTrustManagers(), new SecureRandom());
        return context;
    }

    private static SSLContext trustAll() throws GeneralSecurityException {
        final X509TrustManager trustManager = new X509TrustManager() {
            @Override
            public void checkClientTrusted(final X509Certificate[] chain, final String authType) {
                // The probe proxy has no client certificates.
            }

            @Override
            public void checkServerTrusted(final X509Certificate[] chain, final String authType) {
                // The probe's PostgreSQL has the image's self-signed certificate.
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        };
        final SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, new TrustManager[] { trustManager }, new SecureRandom());
        return context;
    }

    private static void closeQuietly(final Socket socket) {
        try {
            socket.close();
        } catch (final IOException _) {
            // Already closed.
        }
    }

    @Override
    public void close() throws IOException {
        this.server.close();
        dropConnections();
    }

    /** The plain bytes of one connection, in both directions, and how it was encrypted. */
    static final class Recording {
        private final String label;
        private final int number;
        private final ByteArrayOutputStream fromClient = new ByteArrayOutputStream();
        private final ByteArrayOutputStream fromServer = new ByteArrayOutputStream();
        private final List<String> notes = new CopyOnWriteArrayList<>();
        private volatile String failure = "";
        private volatile String clientTls = "";
        private volatile boolean upstreamTls;

        Recording(final String label, final int number) {
            this.label = label;
            this.number = number;
        }

        String label() {
            return this.label;
        }

        int number() {
            return this.number;
        }

        ByteArrayOutputStream fromClient() {
            return this.fromClient;
        }

        ByteArrayOutputStream fromServer() {
            return this.fromServer;
        }

        byte[] clientBytes() {
            synchronized (this.fromClient) {
                return this.fromClient.toByteArray();
            }
        }

        byte[] serverBytes() {
            synchronized (this.fromServer) {
                return this.fromServer.toByteArray();
            }
        }

        String clientTls() {
            return this.clientTls;
        }

        void clientTls(final String clientTls) {
            this.clientTls = clientTls;
        }

        boolean upstreamTls() {
            return this.upstreamTls;
        }

        void upstreamTls(final boolean upstreamTls) {
            this.upstreamTls = upstreamTls;
        }

        List<String> notes() {
            return this.notes;
        }

        void note(final String note) {
            this.notes.add(note);
        }

        String failure() {
            return this.failure;
        }

        void failure(final String failure) {
            this.failure = failure;
        }
    }
}

package net.skycomposer.sgc.database.postgresql;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

import javax.net.ssl.SSLSocket;

/**
 * A scripted stand-in for a reference PostgreSQL in the plugin's unit tests: it accepts TLS after an
 * {@code SSLRequest} with the shared test certificate, runs a SCRAM-shaped exchange (or refuses the password), answers
 * {@code SELECT current_schema()} with its search path, and records every message and startup parameter it receives.
 */
final class FakeReferenceDatabase implements AutoCloseable {
    static final String WRONG_PASSWORD = "wrong";
    static final String FAILING_QUERY = "SELECT 1/0";

    private final ServerSocket server;
    private final List<String> received = new CopyOnWriteArrayList<>();
    private volatile String database = "";
    private volatile String schema = "public";
    private volatile String role = "teller";
    private volatile boolean factsFail;
    private volatile byte status = 'I';
    private volatile boolean tokenLogins;
    /** The schemas, and whether the session's role {@code teller} administers each. */
    private static final Set<String> USABLE = Set.of("accounts");
    private static final Pattern LITERAL = Pattern.compile("E'([^']*)'");

    FakeReferenceDatabase() throws IOException {
        this.server = new ServerSocket(0, 50, InetAddress.getByName("0.0.0.0"));
        Thread.ofVirtual().start(this::accept);
    }

    int port() {
        return this.server.getLocalPort();
    }

    /** @return every message received, as {@code <type> <text>}, and {@code CANCEL} for a cancel request */
    List<String> received() {
        return this.received;
    }

    /** @return the database the forwarded startup named */
    String database() {
        return this.database;
    }

    /** Lets the session's role log in only with a token, as PostgreSQL's OpenID validator does (SASL OAUTHBEARER). */
    void letLogInWithTokens() {
        this.tokenLogins = true;
    }

    private void accept() {
        while (!this.server.isClosed()) {
            try {
                final Socket socket = this.server.accept();
                Thread.ofVirtual().start(() -> serve(socket));
            } catch (final IOException _) {
                return;
            }
        }
    }

    private void serve(final Socket plain) {
        try (plain) {
            final DataInputStream request = new DataInputStream(plain.getInputStream());
            request.readInt();
            request.readInt();
            plain.getOutputStream().write('S');
            plain.getOutputStream().flush();
            final SSLSocket tls = (SSLSocket) TestTls.server().getSocketFactory().createSocket(plain, null, true);
            tls.setUseClientMode(false);
            tls.startHandshake();
            session(new DataInputStream(tls.getInputStream()), tls.getOutputStream());
        } catch (final IOException _) {
            // the relay closed the connection
        }
    }

    private void session(final DataInputStream input, final OutputStream output) throws IOException {
        final int length = input.readInt();
        final int code = input.readInt();
        final byte[] body = input.readNBytes(length - 8);
        if (code == PostgresqlWireProtocolServer.CANCEL_REQUEST) {
            this.received.add("CANCEL");
            return;
        }
        final String[] parameters = new String(body, StandardCharsets.UTF_8).split("\0");
        for (int index = 0; index + 1 < parameters.length; index += 2) {
            if ("database".equals(parameters[index])) {
                this.database = parameters[index + 1];
            }
        }
        if (!login(input, output)) {
            return;
        }
        send(output, 'S', text("search_path", "public"));
        send(output, 'S', text("server_version", "18.1"));
        send(output, 'S', text("client_encoding", "UTF8"));
        send(output, 'S', text("standard_conforming_strings", "on"));
        send(output, 'K', ByteBuffer.allocate(8).putInt(42).putInt(7).array());
        send(output, 'Z', new byte[] { 'I' });
        while (true) {
            final PostgresqlMessage message = PostgresqlMessage.read(input);
            this.received.add(message.type() + " " + (message.type() == 'P' ? message.parsedStatement()
                    : message.firstText()));
            switch (message.type()) {
                case 'Q' -> query(output, message.firstText());
                case 'P' -> {
                    setSearchPath(message.parsedStatement());
                    send(output, '1', new byte[0]);
                }
                case 'F' -> {
                    send(output, 'V', ByteBuffer.allocate(4).putInt(-1).array());
                    send(output, 'Z', new byte[] { 'I' });
                }
                case 'B' -> send(output, '2', new byte[0]);
                case 'E' -> send(output, 'C', text("INSERT 0 1"));
                case 'S' -> send(output, 'Z', new byte[] { this.status });
                case 'X' -> {
                    return;
                }
                default -> {
                    // Describe, Flush, and the rest need no answer here
                }
            }
        }
    }

    private boolean login(final DataInputStream input, final OutputStream output) throws IOException {
        if (this.tokenLogins) {
            return tokenLogin(input, output);
        }
        send(output, 'R', ByteBuffer.allocate(4 + 15).putInt(10).put("SCRAM-SHA-256\0\0".getBytes(StandardCharsets.US_ASCII)).array());
        final PostgresqlMessage first = PostgresqlMessage.read(input);
        this.received.add("p first");
        if (new String(first.body(), StandardCharsets.UTF_8).contains(WRONG_PASSWORD)) {
            PostgresqlMessage.error("FATAL", "28P01", "password authentication failed for user \"teller\"")
                    .write(output);
            return false;
        }
        send(output, 'R', ByteBuffer.allocate(8).putInt(11).putInt(0).array());
        PostgresqlMessage.read(input);
        this.received.add("p final");
        send(output, 'R', ByteBuffer.allocate(8).putInt(12).putInt(0).array());
        send(output, 'R', ByteBuffer.allocate(4).putInt(0).array());
        return true;
    }

    /**
     * Accepts the token {@code valid}; any other one is refused as PostgreSQL refuses it: with the discovery document
     * in a SASL continue, whose answer ends the exchange, then the error.
     */
    private boolean tokenLogin(final DataInputStream input, final OutputStream output) throws IOException {
        send(output, 'R', ByteBuffer.allocate(4 + 13).putInt(10).put("OAUTHBEARER\0\0".getBytes(StandardCharsets.US_ASCII)).array());
        final String response = new String(PostgresqlMessage.read(input).body(), StandardCharsets.UTF_8);
        final String token = response.substring(response.indexOf("auth=Bearer ") + 12, response.indexOf('\u0001', 20));
        this.received.add("p bearer " + token);
        if ("valid".equals(token)) {
            send(output, 'R', ByteBuffer.allocate(4).putInt(0).array());
            return true;
        }
        send(output, 'R', ByteBuffer.allocate(4 + 17).putInt(11).put("{\"status\":\"401\"}".getBytes(StandardCharsets.US_ASCII)).array());
        this.received.add("p " + PostgresqlMessage.read(input).body()[0]);
        PostgresqlMessage.error("FATAL", "28000", "OAuth bearer authentication failed for user \"teller\"").write(output);
        return false;
    }

    private void query(final OutputStream output, final String sql) throws IOException {
        if (sql.equals(PostgresqlSessionRelay.CURRENT_SCHEMA) && this.factsFail) {
            PostgresqlMessage.error("ERROR", "25P02", "current transaction is aborted").write(output);
        } else if (sql.equals(PostgresqlSessionRelay.CURRENT_SCHEMA)) {
            row(output, this.schema, this.schema, "teller", this.role);
        } else if (sql.startsWith("SELECT current_user, ")) {
            final List<String> usable = LITERAL.matcher(sql).results().map(found -> found.group(1))
                    .filter(USABLE::contains).sorted().toList();
            send(output, 'T', new byte[] { 0, 2 });
            for (final String name : usable.isEmpty() ? java.util.Collections.<String>singletonList(null) : usable) {
                send(output, 'D', PostgresqlMessage.dataRow(java.util.Arrays.asList("teller", name)).body());
            }
            send(output, 'C', text("SELECT " + Math.max(1, usable.size())));
        } else if (setSearchPath(sql) || setRole(sql)) {
            send(output, 'C', text("SET"));
        } else if (sql.equals(FAILING_QUERY)) {
            PostgresqlMessage.error("ERROR", "22012", "division by zero").write(output);
        } else if ("BEGIN".equals(sql)) {
            this.status = 'T';
            send(output, 'C', text("BEGIN"));
        } else if ("ROLLBACK".equals(sql)) {
            this.status = 'I';
            send(output, 'C', text("ROLLBACK"));
        } else if ("COMMIT".equals(sql)) {
            this.status = 'I';
            send(output, 'C', text("COMMIT"));
        } else {
            send(output, 'C', text("SELECT 1"));
        }
        send(output, 'Z', new byte[] { this.status });
    }

    private static void row(final OutputStream output, final String... values) throws IOException {
        send(output, 'T', new byte[] { 0, 1 });
        send(output, 'D', PostgresqlMessage.dataRow(java.util.Arrays.asList(values)).body());
        send(output, 'C', text("SELECT 1"));
    }

    /** Answers the gateway's question for the session's facts with an error from now on. */
    void failFacts() {
        this.factsFail = true;
    }

    private boolean setRole(final String sql) {
        if (sql.startsWith("SET ROLE ")) {
            this.role = sql.substring("SET ROLE ".length());
            return true;
        }
        if ("RESET ROLE".equals(sql)) {
            this.role = "teller";
            return true;
        }
        return false;
    }

    private boolean setSearchPath(final String sql) {
        if (sql.startsWith("SET search_path TO ")) {
            this.schema = sql.substring("SET search_path TO ".length());
            return true;
        }
        return false;
    }

    private static byte[] text(final String... values) {
        final ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (final String value : values) {
            body.writeBytes(value.getBytes(StandardCharsets.UTF_8));
            body.write(0);
        }
        return body.toByteArray();
    }

    private static void send(final OutputStream output, final char type, final byte[] body) throws IOException {
        new PostgresqlMessage(type, body).write(output);
    }

    @Override
    public void close() throws IOException {
        this.server.close();
    }
}

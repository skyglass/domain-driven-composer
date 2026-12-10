package io.github.skyglass.ddc.database.postgresql;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import io.github.skyglass.ddc.database.spi.LoginCredentials;
import io.github.skyglass.ddc.database.spi.ProviderEndpoint;
import io.github.skyglass.ddc.identity.spi.AccessToken;

/**
 * Lets PostgreSQL's JDBC driver log in with an OAUTHBEARER token, which it cannot do itself (DB-8): the driver's socket
 * is the reference connector's TLS connection to PostgreSQL ({@code verify-full}, ADR-161), and while the login runs,
 * the shim reads what PostgreSQL sends, answers its OAUTHBEARER request with the client's token, and passes everything
 * else on; after the login the session is the driver's, unchanged. A password login passes through, and the driver
 * runs SCRAM itself. Everything runs on the driver's own thread.
 */
public final class PostgresqlLoginShim {
    private static final Map<String, Target> TARGETS = new ConcurrentHashMap<>();

    private PostgresqlLoginShim() {
    }

    /**
     * Registers a session's target, for the driver's properties.
     *
     * @param endpoint where the database is
     * @param login    the client's own login
     * @return the key to pass as the driver's {@code socketFactoryArg}; remove it with {@link #forget(String)}
     */
    static String register(final ProviderEndpoint endpoint, final LoginCredentials login) {
        final String key = UUID.randomUUID().toString();
        TARGETS.put(key, new Target(endpoint, login));
        return key;
    }

    /** @param key a key of {@link #register}, whose session ended */
    static void forget(final String key) {
        TARGETS.remove(key);
    }

    /** The driver's socket factory, found by its class name and given the key of its session. */
    public static final class SocketFactory extends javax.net.SocketFactory {
        private final Target target;

        /** @param properties the driver's properties, with the key in {@code socketFactoryArg} */
        public SocketFactory(final Properties properties) {
            final Target found = TARGETS.get(properties.getProperty("socketFactoryArg", ""));
            if (found == null) {
                throw new IllegalStateException("The login shim knows no session for this connection.");
            }
            this.target = found;
        }

        @Override
        public Socket createSocket() {
            return ReferenceConnector.shimSocket(this.target.endpoint(), (database, answers) -> switch (this.target.login()) {
                case LoginCredentials.Token token -> new BearerLogin(database, answers, token.token());
                case LoginCredentials.Password _ -> database;
            });
        }

        @Override
        public Socket createSocket(final String host, final int port) {
            throw new UnsupportedOperationException("the driver connects the socket itself");
        }

        @Override
        public Socket createSocket(final String host, final int port, final InetAddress local, final int localPort) {
            throw new UnsupportedOperationException("the driver connects the socket itself");
        }

        @Override
        public Socket createSocket(final InetAddress host, final int port) {
            throw new UnsupportedOperationException("the driver connects the socket itself");
        }

        @Override
        public Socket createSocket(final InetAddress host, final int port, final InetAddress local,
                final int localPort) {
            throw new UnsupportedOperationException("the driver connects the socket itself");
        }
    }

    /**
     * What the driver reads from PostgreSQL: during the login, PostgreSQL's OAUTHBEARER request is answered with the
     * token instead of reaching the driver; from AuthenticationOk on, the bytes pass unchanged.
     */
    static final class BearerLogin extends InputStream {
        private final DataInputStream database;
        private final OutputStream toDatabase;
        private final AccessToken token;
        private byte[] pending = new byte[0];
        private int position;
        private boolean loggingIn = true;

        /**
         * @param database   what PostgreSQL sends
         * @param toDatabase where the shim's answers to PostgreSQL go
         * @param token      the client's token
         */
        BearerLogin(final InputStream database, final OutputStream toDatabase, final AccessToken token) {
            this.database = new DataInputStream(database);
            this.toDatabase = toDatabase;
            this.token = token;
        }

        @Override
        public int read() throws IOException {
            final byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
        }

        @Override
        public int read(final byte[] buffer, final int offset, final int length) throws IOException {
            if (this.position < this.pending.length) {
                final int count = Math.min(length, this.pending.length - this.position);
                System.arraycopy(this.pending, this.position, buffer, offset, count);
                this.position += count;
                return count;
            }
            if (!this.loggingIn) {
                return this.database.read(buffer, offset, length);
            }
            this.pending = next();
            this.position = 0;
            return read(buffer, offset, length);
        }

        @Override
        public int available() throws IOException {
            return this.pending.length - this.position + (this.loggingIn ? 0 : this.database.available());
        }

        @Override
        public void close() throws IOException {
            this.database.close();
        }

        /** @return the next message for the driver, after answering every OAUTHBEARER request before it */
        private byte[] next() throws IOException {
            PostgresqlMessage message = PostgresqlMessage.read(this.database);
            for (PostgresqlMessage answer = answerTo(message); answer != null; answer = answerTo(message)) {
                answer.write(this.toDatabase);
                this.toDatabase.flush();
                message = PostgresqlMessage.read(this.database);
            }
            if (message.type() == 'R') {
                this.loggingIn = PostgresqlLoginForwarder.kind(message) != PostgresqlLoginForwarder.AUTHENTICATION_OK;
            }
            final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            message.write(bytes);
            return bytes.toByteArray();
        }

        /** @return the shim's answer to PostgreSQL's OAUTHBEARER request, or {@code null} for a message to pass on */
        private PostgresqlMessage answerTo(final PostgresqlMessage message) {
            if (message.type() != 'R') {
                return null;
            }
            final int kind = PostgresqlLoginForwarder.kind(message);
            if (kind == PostgresqlLoginForwarder.SASL && PostgresqlLoginForwarder.mechanisms(message)
                    .contains(PostgresqlLoginForwarder.OAUTHBEARER)) {
                return PostgresqlLoginForwarder.initialResponse(this.token.value());
            }
            if (kind == PostgresqlLoginForwarder.SASL_CONTINUE) {
                return new PostgresqlMessage('p', new byte[] { PostgresqlLoginForwarder.SEPARATOR });
            }
            return null;
        }
    }

    private record Target(ProviderEndpoint endpoint, LoginCredentials login) {
    }
}

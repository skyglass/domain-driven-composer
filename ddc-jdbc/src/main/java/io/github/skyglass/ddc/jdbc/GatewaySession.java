package io.github.skyglass.ddc.jdbc;

import java.sql.SQLException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * One logged-in session of the gateway's protocol: the login, the commands, and the database's errors as the
 * {@link SQLException} the database's own driver throws, with the database's SQLSTATE and message unchanged.
 */
final class GatewaySession {
    /** The protocol version the driver speaks. */
    static final int PROTOCOL_VERSION = 1;
    private static final String RESPONSE_DATA = "responseData";
    private final Transport transport;
    private final JsonNode loginAnswer;

    private GatewaySession(final Transport transport, final JsonNode loginAnswer) {
        this.transport = transport;
        this.loginAnswer = loginAnswer;
    }

    /**
     * Logs in with the client's own login: a database password, a token, or a client ID and secret, which the gateway
     * exchanges for the client's token. The application's name goes to the database session.
     *
     * @param transport the open connection
     * @param settings  the connection settings
     * @return the session
     * @throws SQLException when the gateway or the database refuses the login
     */
    static GatewaySession logIn(final Transport transport, final ConnectionSettings settings) throws SQLException {
        final ObjectNode login = Json.command("login").put("protocolVersion", PROTOCOL_VERSION)
                .put("database", settings.database());
        switch (settings.login()) {
        case PASSWORD -> login.put("user", settings.user()).put("password", settings.password().reveal());
        case TOKEN -> login.put("user", settings.user()).put("accessToken", settings.token());
        case CLIENT_SECRET -> login.put("clientId", settings.user()).put("clientSecret", settings.password().reveal());
        }
        login.put("clientName", settings.applicationName()).put("clientVersion", DdcDriver.VERSION)
                .put("driverName", DdcDriver.NAME + " " + DdcDriver.VERSION);
        final JsonNode answer = await(transport.send(login));
        failOnError(answer);
        return new GatewaySession(transport, answer.path(RESPONSE_DATA));
    }

    /** @return the login's answer: the protocol version, the provider, and the session's ID */
    JsonNode loginAnswer() {
        return this.loginAnswer;
    }

    /**
     * @param command a command
     * @return its answer's {@code responseData}, empty when the answer has none
     * @throws SQLException the database's or the gateway's error, or a lost connection
     */
    JsonNode answer(final ObjectNode command) throws SQLException {
        final JsonNode answer = await(this.transport.send(command));
        failOnError(answer);
        return answer.path(RESPONSE_DATA);
    }

    /**
     * Waits for a command's answer on the caller's thread, and runs {@code onTimeout} once when it takes longer than
     * the timeout; the answer that follows, such as the database's {@code 57014} after a cancel, is the result.
     *
     * @param command   a command
     * @param timeout   the time to wait before {@code onTimeout}
     * @param onTimeout what to do when the time is up, such as sending a cancel
     * @return its answer's {@code responseData}, empty when the answer has none
     * @throws SQLException the database's or the gateway's error, or a lost connection
     */
    JsonNode answer(final ObjectNode command, final Duration timeout, final Runnable onTimeout) throws SQLException {
        final CompletableFuture<JsonNode> pending = this.transport.send(command);
        try {
            pending.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (final TimeoutException exception) {
            onTimeout.run();
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw WebSocketTransport.lost(exception);
        } catch (final ExecutionException exception) {
            throw WebSocketTransport.lost(exception.getCause());
        }
        final JsonNode answer = await(pending);
        failOnError(answer);
        return answer.path(RESPONSE_DATA);
    }

    /**
     * Sends a command without waiting for its answer, such as a cancel from another thread.
     *
     * @param command a command
     * @return its answer, once it comes
     */
    CompletableFuture<JsonNode> send(final ObjectNode command) {
        return this.transport.send(command);
    }

    /** @return whether the connection is open */
    boolean isOpen() {
        return this.transport.isOpen();
    }

    /** Ends the session and its connection. */
    void close() {
        try {
            if (this.transport.isOpen()) {
                await(this.transport.send(Json.command("disconnect")));
            }
        } catch (final SQLException ignored) {
            // The connection ends anyway.
        } finally {
            this.transport.close();
        }
    }

    private static JsonNode await(final CompletableFuture<JsonNode> answer) throws SQLException {
        try {
            return answer.get();
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw WebSocketTransport.lost(exception);
        } catch (final ExecutionException exception) {
            throw WebSocketTransport.lost(exception.getCause());
        }
    }

    private static void failOnError(final JsonNode answer) throws SQLException {
        if (!"ok".equals(answer.path("status").asString(""))) {
            throw error(answer.path("exception"));
        }
    }

    /**
     * @param exception the answer's {@code exception}
     * @return the error, with the database's or the gateway's SQLSTATE and text
     */
    static SQLException error(final JsonNode exception) {
        return new SQLException(exception.path("text").asString(""), exception.path("sqlState").asString(""));
    }
}

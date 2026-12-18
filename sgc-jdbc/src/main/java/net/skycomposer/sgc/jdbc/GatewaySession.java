package net.skycomposer.sgc.jdbc;

import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.SQLNonTransientConnectionException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

import net.skycomposer.sgc.errors.ErrorMessage;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * One logged-in session of the gateway's protocol: the login, the commands, and the database's errors as the
 * {@link SQLException} the database's own driver throws, with the database's SQLSTATE and message unchanged.
 *
 * <p>
 * After its connection dropped, or after the gateway ended it, the session connects again before the next command,
 * only outside a transaction, and never sends a command again that may have reached the gateway (ADR-195).
 */
final class GatewaySession {
    /** The protocol version the driver speaks. */
    static final int PROTOCOL_VERSION = 1;
    /** The generation a command is not bound to: it may run on whichever connection the session has. */
    static final int ANY_GENERATION = -1;
    private static final String RESPONSE_DATA = "responseData";
    /** The SQLSTATE of a warning the gateway sends, as the database's own driver gives a notice. */
    private static final String WARNING = "01000";
    private static final String ATTRIBUTES_KEY = "attributes";
    private static final String AUTOCOMMIT = "autocommit";
    private static final String LOST = "08006";
    private static final String FULL = "53300";
    private static final String COMMIT = "commit";
    private static final String ROLLBACK = "rollback";
    /** The commands that run SQL, and so may have changed the database when their answer is lost. */
    private static final Set<String> STATEMENTS = Set.of("execute", "executeBatch", "executePreparedStatement",
            COMMIT);
    private final ConnectionSettings settings;
    private final Opener opener;
    private final ObjectNode attributes = Json.MAPPER.createObjectNode();
    private SQLWarning warnings;
    private final AtomicReference<Transport> transport = new AtomicReference<>();
    private JsonNode loginAnswer;
    private int host;
    private int generation;
    private boolean transactionOpen;

    /** Opens a connection to one gateway instance. */
    @FunctionalInterface
    interface Opener {
        /**
         * @param address one of the URL's hosts
         * @return the open connection
         * @throws SQLException when the instance cannot be reached
         */
        Transport open(ConnectionSettings.Address address) throws SQLException;
    }

    private GatewaySession(final ConnectionSettings settings, final Opener opener) {
        this.settings = settings;
        this.opener = opener;
    }

    /**
     * Logs in with the client's own login on the first host of the URL that can be reached: a database password, a
     * token, or a client ID and secret, which the gateway exchanges for the client's token. The application's name
     * goes to the database session.
     *
     * @param settings the connection settings
     * @param opener   opens a connection to one host
     * @return the session
     * @throws SQLException when no host can be reached, or the gateway or the database refuses the login
     */
    // [impl -> dsn~jdbc-driver-reconnects-only-between-statements~1]
    static GatewaySession logIn(final ConnectionSettings settings, final Opener opener) throws SQLException {
        final GatewaySession session = new GatewaySession(settings, opener);
        session.connect(0);
        return session;
    }

    private void connect(final int first) throws SQLException {
        final List<ConnectionSettings.Address> hosts = this.settings.hosts();
        final List<SQLException> failures = new ArrayList<>();
        for (int tried = 0; tried < hosts.size(); tried++) {
            final int index = (first + tried) % hosts.size();
            final SQLException failure = logInAt(hosts.get(index));
            if (failure == null) {
                this.host = index;
                return;
            }
            failures.add(failure);
        }
        final SQLException unreachable = failures.get(0);
        failures.subList(1, failures.size()).forEach(unreachable::addSuppressed);
        throw unreachable;
    }

    /**
     * @return {@code null} when the host took the login, or why the next host may: it cannot be reached, or it is full
     * @throws SQLException when the gateway or the database refuses the login itself
     */
    private SQLException logInAt(final ConnectionSettings.Address address) throws SQLException {
        final Transport opened;
        try {
            opened = this.opener.open(address);
        } catch (final SQLException unreachable) {
            return unreachable;
        }
        try {
            logIn(opened);
            return null;
        } catch (final SQLException refusal) {
            if (!FULL.equals(refusal.getSQLState())) {
                throw refusal;
            }
            // A full instance refuses only this login: the next host may take it (ADR-195).
            return refusal;
        }
    }

    private void logIn(final Transport opened) throws SQLException {
        final ObjectNode login = Json.command("login").put("protocolVersion", PROTOCOL_VERSION)
                .put("database", this.settings.database());
        try {
            switch (this.settings.login()) {
            case PASSWORD -> login.put("user", this.settings.user()).put("password", this.settings.password().reveal());
            case TOKEN -> login.put("user", this.settings.user()).put("accessToken", this.settings.token());
            case CLIENT_SECRET -> login.put("clientId", this.settings.user())
                    .put("clientSecret", this.settings.password().reveal());
            }
            login.put("clientName", this.settings.applicationName()).put("clientVersion", SgcDriver.VERSION)
                    .put("driverName", SgcDriver.NAME + " " + SgcDriver.VERSION);
            final JsonNode answer = await(opened.send(login));
            failOnError(answer);
            this.loginAnswer = answer.path(RESPONSE_DATA);
            this.transport.set(opened);
        } catch (final SQLException exception) {
            opened.close();
            throw exception;
        }
    }

    /** @return the login's answer: the protocol version, the provider, and the session's ID */
    JsonNode loginAnswer() {
        return this.loginAnswer;
    }

    /** @return the fetches a result keeps on their way while the application reads */
    int fetchesAhead() {
        return this.settings.fetchesAhead();
    }

    /** @return the number of the connection the session has now, which a reconnect raises */
    synchronized int generation() {
        return this.generation;
    }

    /**
     * Makes sure the session has an open connection: after a drop outside a transaction it connects again, to the next
     * host of the URL or to the same address, and sets the session's attributes again.
     *
     * @throws SQLException when a transaction was lost with its connection, or no host takes the session
     */
    synchronized void connect() throws SQLException {
        if (this.transport.get().isOpen()) {
            return;
        }
        if (this.transactionOpen) {
            this.transactionOpen = false;
            throw transactionLost(null);
        }
        this.transport.get().close();
        try {
            connect(this.host + 1);
        } catch (final SQLException exception) {
            throw this.settings.login() == ConnectionSettings.Login.TOKEN && this.settings.tokenSupplier().isEmpty()
                    && exception.getSQLState() != null && exception.getSQLState().startsWith("28")
                            ? fixedTokenRefused(exception) : exception;
        }
        this.generation++;
        if (!this.attributes.isEmpty()) {
            final ObjectNode command = Json.command("setAttributes");
            command.set(ATTRIBUTES_KEY, this.attributes.deepCopy());
            failOnError(await(this.transport.get().send(command)));
        }
    }

    /**
     * Sets attributes of the session, and keeps them for a reconnect.
     *
     * @param changed the attributes to set
     * @return the session's attributes the answer gives
     * @throws SQLException the database's or the gateway's error
     */
    JsonNode setAttributes(final ObjectNode changed) throws SQLException {
        final ObjectNode command = Json.command("setAttributes");
        command.set(ATTRIBUTES_KEY, changed);
        final JsonNode answer = answer(command);
        synchronized (this) {
            this.attributes.setAll(changed);
            if (changed.path(AUTOCOMMIT).asBoolean(false)) {
                this.transactionOpen = false;
            }
        }
        return answer.path(ATTRIBUTES_KEY);
    }

    /**
     * @param command a command
     * @return its answer's {@code responseData}, empty when the answer has none
     * @throws SQLException the database's or the gateway's error, or a lost connection
     */
    JsonNode answer(final ObjectNode command) throws SQLException {
        return answer(command, ANY_GENERATION, null, null);
    }

    /**
     * Sends a command and waits for its answer on the caller's thread; with a timeout, it runs {@code onTimeout} once
     * when the answer takes longer, and the answer that follows, such as the database's {@code 57014} after a cancel,
     * is the result.
     *
     * @param command    a command
     * @param generation the connection a handle in the command belongs to, or {@link #ANY_GENERATION}
     * @param timeout    the time to wait before {@code onTimeout}, or {@code null} to wait without one
     * @param onTimeout  what to do when the time is up, such as sending a cancel
     * @return its answer's {@code responseData}, empty when the answer has none
     * @throws SQLException the database's or the gateway's error, or a lost connection
     */
    JsonNode answer(final ObjectNode command, final int generation, final Duration timeout, final Runnable onTimeout)
            throws SQLException {
        if (rolledBackWithoutConnection(command.path("command").asString(""))) {
            return Json.MAPPER.createObjectNode();
        }
        return answer(ask(command, generation), timeout, onTimeout, false);
    }

    /**
     * A command sent ahead of the moment its answer is needed.
     *
     * @param command    the command
     * @param generation the connection a handle in the command belongs to, or {@link #ANY_GENERATION}
     * @param answer     its answer, once it comes
     */
    record Pending(ObjectNode command, int generation, CompletableFuture<JsonNode> answer) {
    }

    /**
     * Sends a command now, for {@link #answer(Pending)} to wait for its answer later; the gateway answers commands in
     * the order they were sent.
     *
     * @param command    a command
     * @param generation the connection a handle in the command belongs to, or {@link #ANY_GENERATION}
     * @return the command on its way
     * @throws SQLException when the connection cannot be opened, or was replaced since the handle was given
     */
    Pending ask(final ObjectNode command, final int generation) throws SQLException {
        connect();
        if (generation != ANY_GENERATION && generation != generation()) {
            throw replaced();
        }
        return new Pending(command, generation, this.transport.get().send(command));
    }

    /**
     * @param pending a command sent by {@link #ask(ObjectNode, int)}
     * @return its answer's {@code responseData}, empty when the answer has none
     * @throws SQLException the database's or the gateway's error, or a lost connection
     */
    JsonNode answer(final Pending pending) throws SQLException {
        return answer(pending, null, null, false);
    }

    private JsonNode answer(final Pending pending, final Duration timeout, final Runnable onTimeout,
            final boolean retried) throws SQLException {
        final String name = pending.command().path("command").asString("");
        final JsonNode answer;
        try {
            answer = timeout == null ? pending.answer().get() : timed(pending.answer(), timeout, onTimeout);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw WebSocketTransport.lost(exception);
        } catch (final ExecutionException exception) {
            if (exception.getCause() instanceof NotSent && !retried) {
                return answer(ask(pending.command(), pending.generation()), timeout, onTimeout, true);
            }
            throw lostOnTheWay(name, exception.getCause());
        }
        failOnError(answer);
        ran(name);
        noticed(answer.path("warnings"));
        return answer.path(RESPONSE_DATA);
    }

    /** A rollback on a dropped connection has nothing left to undo: the database rolled the transaction back. */
    private boolean rolledBackWithoutConnection(final String name) {
        if (!ROLLBACK.equals(name) || this.transport.get().isOpen()) {
            return false;
        }
        synchronized (this) {
            this.transactionOpen = false;
        }
        return true;
    }

    private static JsonNode timed(final CompletableFuture<JsonNode> pending, final Duration timeout,
            final Runnable onTimeout) throws InterruptedException, ExecutionException {
        try {
            return pending.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (final TimeoutException exception) {
            onTimeout.run();
            return pending.get();
        }
    }

    private synchronized void ran(final String name) {
        if (COMMIT.equals(name) || ROLLBACK.equals(name)) {
            this.transactionOpen = false;
        } else if (STATEMENTS.contains(name) && !this.attributes.path(AUTOCOMMIT).asBoolean(true)) {
            this.transactionOpen = true;
        }
    }

    private synchronized SQLException lostOnTheWay(final String name, final Throwable cause) {
        if (this.transactionOpen && !COMMIT.equals(name)) {
            this.transactionOpen = false;
            return transactionLost(cause);
        }
        this.transactionOpen = false;
        if (COMMIT.equals(name)) {
            return commitUnknown(cause);
        }
        if (!STATEMENTS.contains(name)) {
            return WebSocketTransport.lost(cause);
        }
        return new SQLNonTransientConnectionException(ErrorMessage.error("E-JDBC-29")
                .message("The connection to the gateway was lost after the statement was sent: {{cause|uq}}.",
                        String.valueOf(cause.getMessage()))
                .mitigation("Check whether the statement took effect before you run it again; the driver never sends "
                        + "it again, and the next statement connects again.")
                .toString(), LOST, cause);
    }

    /** A commit whose answer was lost may have committed: its outcome is unknown, SQLSTATE 08007. */
    private static SQLException commitUnknown(final Throwable cause) {
        return new SQLNonTransientConnectionException(ErrorMessage.error("E-JDBC-33")
                .message("The connection to the gateway was lost after the commit was sent, so whether the "
                        + "transaction was committed is unknown: {{cause|uq}}.", String.valueOf(cause.getMessage()))
                .mitigation("Check whether the transaction's changes are in the database before you run it again; "
                        + "the driver never sends the commit again, and the next statement connects again.")
                .toString(), "08007", cause);
    }

    private static SQLException transactionLost(final Throwable cause) {
        return new SQLNonTransientConnectionException(ErrorMessage.error("E-JDBC-30")
                .message("The connection to the gateway was lost in a transaction, so the database rolled it back.")
                .mitigation("Run the transaction again; the next statement connects again.").toString(), LOST, cause);
    }

    private static SQLException fixedTokenRefused(final SQLException refusal) {
        return new SQLException(ErrorMessage.error("E-JDBC-31")
                .message("The driver cannot log in again with the access token it was given: {{refusal|uq}}.",
                        refusal.getMessage())
                .mitigation("Give the driver a token supplier as the property sgc.tokenSupplier, or log in with "
                        + "login=client-secret, whose tokens the gateway renews.")
                .toString(), "28000", refusal);
    }

    private static SQLException replaced() {
        return new SQLNonTransientConnectionException(ErrorMessage.error("E-JDBC-32")
                .message("The connection this result or statement belonged to was lost, and the driver connected "
                        + "again.")
                .mitigation("Run the statement again.").toString(), LOST);
    }

    /**
     * Sends a command without waiting for its answer, such as a cancel from another thread.
     *
     * @param command a command
     * @return its answer, once it comes
     */
    CompletableFuture<JsonNode> send(final ObjectNode command) {
        return this.transport.get().send(command);
    }

    /** @return whether the connection is open */
    boolean isOpen() {
        return this.transport.get().isOpen();
    }

    /** Ends the session and its connection. */
    void close() {
        final Transport current = this.transport.get();
        try {
            if (current.isOpen()) {
                await(current.send(Json.command("disconnect")));
            }
        } catch (final SQLException ignored) {
            // The connection ends anyway.
        } finally {
            current.close();
        }
    }

    private static JsonNode await(final CompletableFuture<JsonNode> answer) throws SQLException {
        try {
            return answer.get();
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw WebSocketTransport.lost(exception);
        } catch (final ExecutionException exception) {
            if (exception.getCause() instanceof SessionEnded ended) {
                throw new SQLException(ended.getMessage(), ended.sqlState(), ended);
            }
            throw WebSocketTransport.lost(exception.getCause());
        }
    }

    /** Keeps the warnings the gateway sent with an answer, such as {@code W-SGC-96} of an asynchronous write. */
    private synchronized void noticed(final JsonNode texts) {
        for (final JsonNode text : texts) {
            this.warnings = chained(this.warnings, new SQLWarning(text.asString(""), WARNING));
        }
    }

    /**
     * @return the warnings the gateway sent since they were last taken, chained in the order they came; {@code null}
     *         when there are none
     */
    synchronized SQLWarning takeWarnings() {
        final SQLWarning taken = this.warnings;
        this.warnings = null;
        return taken;
    }

    /**
     * @param first the warnings so far, or {@code null}
     * @param next  the warnings to chain after them, or {@code null}
     * @return both, chained
     */
    static SQLWarning chained(final SQLWarning first, final SQLWarning next) {
        if (first == null) {
            return next;
        }
        if (next != null) {
            first.setNextWarning(next);
        }
        return first;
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

package io.github.skyglass.ddc.database.postgresql;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ExecutionException;
import java.util.regex.Pattern;

import io.github.skyglass.ddc.database.spi.ProtocolSession;
import io.github.skyglass.ddc.database.spi.ProtocolStreams;
import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * Relays one logged-in session in both directions, message by message and unchanged (ADR-57). Before a simple query
 * or a {@code Parse} goes on, the gateway decides its route by the session's schema (ADR-177):
 * <ul>
 * <li>A refused statement does not reach the database: the relay sends it a {@code Sync} in its place, and answers
 * the client with an {@code ErrorResponse} (SQLSTATE {@code 0A000}) just before the {@code ReadyForQuery} that the
 * {@code Sync} returns, so the answers of a pipeline keep their order; in the extended protocol it drops the client's
 * messages until its {@code Sync}, as PostgreSQL does after an error.</li>
 * <li>After a statement that can change the search path, the relay asks the database for {@code current_schema()}
 * and holds the statement's {@code ReadyForQuery} back until the answer arrived, so the client's next statement is
 * routed by its new schema.</li>
 * </ul>
 * Every simple query, {@code Sync}, and function call returns exactly one {@code ReadyForQuery}; the relay keeps what
 * it expects of each in the order it sent them.
 */
final class PostgresqlSessionRelay {
    static final String CURRENT_SCHEMA = "SELECT current_schema()";
    private static final List<Pattern> CHANGES_SEARCH_PATH = List.of(
            Pattern.compile("(?is)(^|;)\\s*SET\\s+((SESSION|LOCAL)\\s+)?search_path\\b"),
            Pattern.compile("(?is)(^|;)\\s*RESET\\s+(search_path|ALL)\\b"),
            Pattern.compile("(?is)(^|;)\\s*DISCARD\\s+ALL\\b"));
    private static final String NOT_SUPPORTED = "0A000";

    private final ProtocolStreams client;
    private final ProtocolStreams database;
    private final ProtocolSession session;
    private final String reference;
    private final ConcurrentLinkedDeque<Expected> expected = new ConcurrentLinkedDeque<>();
    private volatile String schema;
    private volatile boolean closed;

    private String refusalUntilSync;
    private boolean refreshAtSync;

    private String schemaAnswer;
    private boolean errorSinceReady;
    private PostgresqlMessage heldReady;

    /** What the relay expects of the database up to its next {@code ReadyForQuery}. */
    private record Expected(boolean internal, Optional<String> refusal, boolean refreshSchema) {
        static Expected client(final boolean refreshSchema) {
            return new Expected(false, Optional.empty(), refreshSchema);
        }

        static Expected refused(final String refusal) {
            return new Expected(false, Optional.of(refusal), false);
        }

        static Expected schemaQuery() {
            return new Expected(true, Optional.empty(), false);
        }
    }

    PostgresqlSessionRelay(final ProtocolStreams client, final ProtocolStreams database, final ProtocolSession session,
            final String reference, final String schema) {
        this.client = client;
        this.database = database;
        this.session = session;
        this.reference = reference;
        this.schema = schema;
    }

    /**
     * Relays until either side closes; the caller closes both connections afterwards.
     *
     * @throws InterruptedException if the relay is interrupted
     */
    void run() throws InterruptedException {
        final CompletableFuture<Void> answers = CompletableFuture.runAsync(this::relayAnswers, this.session.threads());
        try {
            relayRequests();
        } catch (final IOException _) {
            // the client closed the connection, or the database did and the answers stopped
        } finally {
            this.closed = true;
            close(this.database);
        }
        try {
            answers.get();
        } catch (final ExecutionException _) {
            // the answers' relay ended with the connection
        }
    }

    private void relayRequests() throws IOException {
        while (true) {
            final PostgresqlMessage message = PostgresqlMessage.read(this.client.input());
            switch (message.type()) {
                case 'Q' -> query(message);
                case 'P' -> parse(message);
                case 'S' -> sync(message);
                case 'F' -> {
                    this.expected.add(Expected.client(false));
                    message.write(this.database.output());
                }
                case 'X' -> {
                    message.write(this.database.output());
                    return;
                }
                default -> {
                    if (this.refusalUntilSync == null) {
                        message.write(this.database.output());
                    }
                }
            }
        }
    }

    private void query(final PostgresqlMessage message) throws IOException {
        final String statement = message.firstText();
        final Optional<String> refusal = refusal(statement);
        if (refusal.isPresent()) {
            this.expected.add(Expected.refused(refusal.get()));
            new PostgresqlMessage('S', new byte[0]).write(this.database.output());
            return;
        }
        final boolean refresh = changesSearchPath(statement);
        this.expected.add(Expected.client(refresh));
        message.write(this.database.output());
        askSchemaIf(refresh);
    }

    private void parse(final PostgresqlMessage message) throws IOException {
        if (this.refusalUntilSync != null) {
            return;
        }
        final String statement = message.parsedStatement();
        final Optional<String> refusal = refusal(statement);
        if (refusal.isPresent()) {
            this.refusalUntilSync = refusal.get();
            return;
        }
        this.refreshAtSync |= changesSearchPath(statement);
        message.write(this.database.output());
    }

    private void sync(final PostgresqlMessage message) throws IOException {
        if (this.refusalUntilSync != null) {
            this.expected.add(Expected.refused(this.refusalUntilSync));
            this.refusalUntilSync = null;
        } else {
            this.expected.add(Expected.client(this.refreshAtSync));
        }
        message.write(this.database.output());
        final boolean refresh = this.refreshAtSync;
        this.refreshAtSync = false;
        askSchemaIf(refresh);
    }

    private static boolean changesSearchPath(final String statement) {
        return CHANGES_SEARCH_PATH.stream().anyMatch(pattern -> pattern.matcher(statement).find());
    }

    private void askSchemaIf(final boolean refresh) throws IOException {
        if (refresh) {
            this.expected.add(Expected.schemaQuery());
            PostgresqlMessage.ofText('Q', CURRENT_SCHEMA).write(this.database.output());
        }
    }

    private Optional<String> refusal(final String statement) {
        try {
            return this.session.refusal(statement, this.schema, this.reference);
        } catch (final RuntimeException exception) {
            return Optional.of(ErrorMessage.error("E-PG-5")
                    .message("The gateway cannot decide the route of the statement: {{reason}}.",
                            exception.getClass().getSimpleName())
                    .mitigation("Send the statement again; if it keeps failing, check the gateway's log and its "
                            + "configuration database.")
                    .toString());
        }
    }

    private void relayAnswers() {
        try {
            while (!this.closed) {
                answer(PostgresqlMessage.read(this.database.input()));
            }
        } catch (final IOException _) {
            // the database closed the connection, or the client did and the requests stopped
        } finally {
            close(this.client);
        }
    }

    private void answer(final PostgresqlMessage message) throws IOException {
        final Expected next = this.expected.peek();
        if (next != null && next.internal()) {
            schemaAnswer(message);
            return;
        }
        switch (message.type()) {
            case 'E' -> {
                this.errorSinceReady = true;
                message.write(this.client.output());
            }
            case 'Z' -> ready(message);
            default -> message.write(this.client.output());
        }
    }

    private void ready(final PostgresqlMessage message) throws IOException {
        final Expected done = this.expected.poll();
        final Optional<String> refusal = done == null ? Optional.empty() : done.refusal();
        if (refusal.isPresent() && !this.errorSinceReady) {
            PostgresqlMessage.error("ERROR", NOT_SUPPORTED, refusal.get()).write(this.client.output());
        }
        this.errorSinceReady = false;
        if (done != null && done.refreshSchema()) {
            this.heldReady = message;
        } else {
            message.write(this.client.output());
        }
    }

    private void schemaAnswer(final PostgresqlMessage message) throws IOException {
        switch (message.type()) {
            case 'D' -> this.schemaAnswer = message.firstValue();
            case 'T', 'C', 'E' -> {
                // the gateway's own query: its answer is not the client's
            }
            case 'Z' -> {
                this.expected.poll();
                if (this.schemaAnswer != null) {
                    this.schema = this.schemaAnswer;
                }
                this.schemaAnswer = null;
                if (this.heldReady != null) {
                    this.heldReady.write(this.client.output());
                    this.heldReady = null;
                }
            }
            default -> message.write(this.client.output());
        }
    }

    private static void close(final ProtocolStreams side) {
        try {
            side.output().close();
        } catch (final IOException _) {
            // already closed
        }
    }
}

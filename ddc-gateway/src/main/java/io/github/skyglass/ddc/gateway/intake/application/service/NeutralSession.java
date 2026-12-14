package io.github.skyglass.ddc.gateway.intake.application.service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.skyglass.ddc.database.spi.MetadataQuery;
import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.ResultRows;
import io.github.skyglass.ddc.database.spi.SessionLease;
import io.github.skyglass.ddc.database.spi.StatementResult;
import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.intake.domain.NeutralProtocolAdmission;
import io.github.skyglass.ddc.gateway.intake.domain.Refusal;

/**
 * One logged-in session of the gateway's WebSocket protocol (ADR-152): it runs the client's commands on its provider's
 * session of the client's own login, keeps the handles of its open results and prepared statements, and tells the
 * session keeper whether it is in a transaction (ADR-181). Its commands come one after the other; only
 * {@link #cancel()} comes from another thread.
 */
public final class NeutralSession implements AutoCloseable {
    /** The attribute that says whether each statement commits on its own. */
    public static final String AUTOCOMMIT = "autocommit";
    /** The attribute that names the schema of unqualified names. */
    public static final String CURRENT_SCHEMA = "currentSchema";
    /** The attribute that makes the session's transactions read-only. */
    public static final String READ_ONLY = "readOnly";
    private static final String UNKNOWN_HANDLE = "E-DDC-55";

    private final ProviderSession session;
    private final SessionLease lease;
    /** The SQLSTATE of a session that ends because its access token expired. */
    static final String TOKEN_EXPIRED = "08006";

    private final CompletableFuture<Refusal> end = new CompletableFuture<>();
    private final Map<Integer, ResultRows> results = new ConcurrentHashMap<>();
    private final Map<Integer, ProviderSession.PreparedStatement> statements = new ConcurrentHashMap<>();
    private final AtomicInteger handles = new AtomicInteger();
    private boolean autocommitOn = true;
    private boolean readOnly;

    /**
     * @param session  the provider's session of the client's own login
     * @param lease    the session's lease of the instance's session limit
     * @param tokenEnd completes with the message that ends the session when its token expires; never for a password
     */
    NeutralSession(final ProviderSession session, final SessionLease lease, final CompletableFuture<String> tokenEnd) {
        this.session = session;
        this.lease = lease;
        lease.end().thenAccept(refused -> this.end.complete(new Refusal(refused.sqlState(), refused.message())));
        tokenEnd.thenAccept(message -> this.end.complete(new Refusal(TOKEN_EXPIRED, message)));
    }

    /** @return completes with why the session ends: the instance drains, or the token expired */
    public CompletableFuture<Refusal> end() {
        return this.end;
    }

    /**
     * @param sql        the statement
     * @param firstChunk how many rows of a result the answer carries at most
     * @return the statement's result
     * @throws ProviderException when the database refuses the statement
     */
    public NeutralResult execute(final String sql, final int firstChunk) throws ProviderException {
        return answer(this.session.execute(sql), firstChunk);
    }

    /**
     * @param sql the statements, run as one batch
     * @return the rows each statement changed
     * @throws ProviderException when the database refuses the batch
     */
    public NeutralResult.RowCounts executeBatch(final List<String> sql) throws ProviderException {
        final NeutralResult.RowCounts counts = counts(this.session.executeBatch(sql));
        ran();
        return counts;
    }

    /**
     * @param sql a statement with parameters, marked {@code ?}
     * @return the prepared statement's handle
     * @throws ProviderException when the database refuses the statement
     */
    public int prepare(final String sql) throws ProviderException {
        final int handle = this.handles.incrementAndGet();
        this.statements.put(handle, this.session.prepare(sql));
        return handle;
    }

    /**
     * @param handle        a prepared statement's handle
     * @param parameterSets the parameters of one run, or of a batch of several
     * @param firstChunk    how many rows of a result the answer carries at most
     * @return the result of one run, or the row counts of a batch
     * @throws ProviderException when the database refuses, or when the handle is unknown
     */
    public NeutralResult executePrepared(final int handle, final List<List<Object>> parameterSets,
            final int firstChunk) throws ProviderException {
        final ProviderSession.PreparedStatement statement = known(this.statements, handle, "prepared statement");
        if (parameterSets.size() == 1) {
            return answer(statement.execute(parameterSets.getFirst()), firstChunk);
        }
        final NeutralResult.RowCounts counts = counts(statement.executeBatch(parameterSets));
        ran();
        return counts;
    }

    /**
     * @param handle a prepared statement's handle
     * @throws ProviderException when the database refuses, or when the handle is unknown
     */
    public void closePrepared(final int handle) throws ProviderException {
        known(this.statements, handle, "prepared statement").close();
        this.statements.remove(handle);
    }

    /**
     * @param handle a result's handle
     * @param rows   how many rows the chunk carries at most
     * @return the next chunk of the result, which closes when nothing is left
     * @throws ProviderException when the database refuses, or when the handle is unknown
     */
    public NeutralResult.ResultSet fetch(final int handle, final int rows) throws ProviderException {
        final ResultRows result = known(this.results, handle, "result");
        final List<List<Object>> chunk = result.fetch(rows);
        if (chunk.size() < rows) {
            closeResult(handle);
            return new NeutralResult.ResultSet(0, result.columns(), chunk, false);
        }
        return new NeutralResult.ResultSet(handle, result.columns(), chunk, true);
    }

    /**
     * @param handle a result's handle
     * @throws ProviderException when the database refuses, or when the handle is unknown
     */
    public void closeResult(final int handle) throws ProviderException {
        known(this.results, handle, "result").close();
        this.results.remove(handle);
    }

    /**
     * @param query      what the client asks about the database's objects
     * @param firstChunk how many rows the answer carries at most
     * @return the answer as a result
     * @throws ProviderException when the database refuses
     */
    public NeutralResult.ResultSet metadata(final MetadataQuery query, final int firstChunk)
            throws ProviderException {
        return chunked(this.session.metadata(query), firstChunk);
    }

    /**
     * @return the session's attributes: whether each statement commits on its own, the current schema, and whether
     *         its transactions are read-only
     * @throws ProviderException when the database refuses
     */
    public Map<String, Object> attributes() throws ProviderException {
        final Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put(AUTOCOMMIT, this.autocommitOn);
        attributes.put(CURRENT_SCHEMA, this.session.currentSchema());
        attributes.put(READ_ONLY, this.readOnly);
        return attributes;
    }

    /**
     * @param autocommit    whether each statement commits on its own, unchanged when empty
     * @param currentSchema the schema of unqualified names, unchanged when empty
     * @param readOnly      whether the session's transactions are read-only, unchanged when empty
     * @throws ProviderException when the database refuses
     */
    public void setAttributes(final Optional<Boolean> autocommit, final Optional<String> currentSchema,
            final Optional<Boolean> readOnly) throws ProviderException {
        if (currentSchema.isPresent()) {
            this.session.setCurrentSchema(currentSchema.get());
        }
        if (readOnly.isPresent()) {
            this.session.setReadOnly(readOnly.get());
            this.readOnly = readOnly.get();
        }
        if (autocommit.isPresent()) {
            this.session.setAutocommit(autocommit.get());
            this.autocommitOn = autocommit.get();
            if (this.autocommitOn) {
                this.lease.inTransaction(false);
            }
        }
    }

    /** @throws ProviderException when the database refuses the commit */
    public void commit() throws ProviderException {
        try {
            this.session.commit();
        } finally {
            this.lease.inTransaction(false);
        }
    }

    /** @throws ProviderException when the database refuses the rollback */
    public void rollback() throws ProviderException {
        try {
            this.session.rollback();
        } finally {
            this.lease.inTransaction(false);
        }
    }

    /**
     * Releases what an open result of an autocommit session holds in the database, after the client stopped reading it
     * (ADR-187); in the client's own transaction the result stays as it is.
     *
     * @param maxBytes the most bytes of the result's rest the gateway keeps in memory
     * @return what the release did
     * @throws ProviderException when the database fails while the rest is read or the transaction ends
     */
    public ProviderSession.IdleRelease releaseIdleResult(final long maxBytes) throws ProviderException {
        if (this.autocommitOn && !this.results.isEmpty()) {
            return this.session.releaseIdleResult(maxBytes);
        }
        return ProviderSession.IdleRelease.NOTHING_HELD;
    }

    /** Asks the database to cancel the statement that runs now, from any thread. */
    public void cancel() {
        this.session.cancel();
    }

    /** Closes the provider's session, which ends an open transaction, and gives the lease back. */
    @Override
    public void close() {
        try {
            this.session.close();
        } finally {
            this.lease.close();
        }
    }

    private NeutralResult answer(final StatementResult result, final int firstChunk) throws ProviderException {
        ran();
        return switch (result) {
            case StatementResult.Rows(final ResultRows rows) -> chunked(rows, firstChunk);
            case StatementResult.UpdateCount(final long count) -> new NeutralResult.RowCount(count);
        };
    }

    private NeutralResult.ResultSet chunked(final ResultRows rows, final int firstChunk) throws ProviderException {
        final List<List<Object>> chunk = rows.fetch(firstChunk);
        if (chunk.size() < firstChunk) {
            rows.close();
            return new NeutralResult.ResultSet(0, rows.columns(), chunk, false);
        }
        final int handle = this.handles.incrementAndGet();
        this.results.put(handle, rows);
        return new NeutralResult.ResultSet(handle, rows.columns(), chunk, true);
    }

    /** A statement ran: without autocommit, the session is now in a transaction. */
    private void ran() {
        if (!this.autocommitOn) {
            this.lease.inTransaction(true);
        }
    }

    private static NeutralResult.RowCounts counts(final long[] counts) {
        return new NeutralResult.RowCounts(Arrays.stream(counts).boxed().toList());
    }

    private static <T> T known(final Map<Integer, T> handles, final int handle, final String kind)
            throws ProviderException {
        final T known = handles.get(handle);
        if (known == null) {
            throw new ProviderException(NeutralProtocolAdmission.PROTOCOL_VIOLATION,
                    ErrorMessage.error(UNKNOWN_HANDLE).message("The session has no {{kind|uq}} of the handle {{handle}}.",
                            kind, handle)
                            .mitigation("Use a handle that the session answered and has not closed; a result closes "
                                    + "when its last chunk was fetched.")
                            .toString(), null);
        }
        return known;
    }
}

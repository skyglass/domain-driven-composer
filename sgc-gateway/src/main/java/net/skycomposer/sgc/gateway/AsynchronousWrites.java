package net.skycomposer.sgc.gateway;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import net.skycomposer.sgc.database.spi.GatewayAnswer;
import net.skycomposer.sgc.database.spi.SessionSearchPath;

/**
 * The write log of asynchronous writes, which the write intake owns (ADR-149). It is shared support: the statement
 * intake calls it, and the write intake implements it, so neither module depends on the other.
 */
public interface AsynchronousWrites {

    /**
     * Takes an asynchronous write into its schema's write log and waits until it is there.
     *
     * @param write the write, bound, after it passed the intake checks
     * @return {@link GatewayAnswer.Accepted} once it is in the log, a resend of a logged key with the first transaction's
     *         ID; {@link GatewayAnswer.Refused} when it is not in the log
     */
    GatewayAnswer append(AsynchronousWrite write);

    /**
     * An asynchronous write of a client's session, as one transaction of its own.
     *
     * @param reference      the reference its schema belongs to
     * @param schema         the buffered schema it writes
     * @param sql            the statement as the client sent it
     * @param parameters     the text values of its bound parameters, {@code null} for SQL {@code NULL}
     * @param idempotencyKey the client's idempotency key; empty for none
     * @param searchPath     the session's search path at intake
     */
    record AsynchronousWrite(String reference, String schema, String sql, List<String> parameters,
            Optional<String> idempotencyKey, SessionSearchPath searchPath) {
        /** Validates the write and copies its parameters, which may be {@code null}. */
        public AsynchronousWrite {
            Objects.requireNonNull(reference, "reference must not be null");
            Objects.requireNonNull(schema, "schema must not be null");
            Objects.requireNonNull(sql, "sql must not be null");
            Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
            Objects.requireNonNull(searchPath, "searchPath must not be null");
            parameters = Collections.unmodifiableList(new ArrayList<>(parameters));
        }
    }
}

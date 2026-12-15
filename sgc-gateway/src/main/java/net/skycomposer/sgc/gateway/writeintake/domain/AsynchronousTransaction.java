package net.skycomposer.sgc.gateway.writeintake.domain;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * What intake takes of one asynchronous transaction of a buffered schema (ADR-149): its writes with their bound
 * parameters, the idempotency key if any, and the session's {@code search_path} and role at intake, so that the apply
 * finds an unqualified name where the session found it.
 *
 * @param reference      the reference its schema belongs to
 * @param schema         the buffered schema it writes
 * @param writes         its writes, in order, at least one
 * @param idempotencyKey the client's idempotency key, which makes a resend take effect once; empty for none
 * @param searchPath     the session's {@code search_path} at intake
 * @param role           the session's role at intake, for the audit; the apply login acts for no one
 */
@ValueObject
public record AsynchronousTransaction(String reference, String schema, List<Write> writes,
        Optional<String> idempotencyKey, String searchPath, String role) {

    /** Validates the transaction and copies its writes. */
    public AsynchronousTransaction {
        Objects.requireNonNull(reference, "reference must not be null");
        Objects.requireNonNull(schema, "schema must not be null");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
        Objects.requireNonNull(searchPath, "searchPath must not be null");
        Objects.requireNonNull(role, "role must not be null");
        writes = List.copyOf(writes);
        if (writes.isEmpty()) {
            throw new IllegalArgumentException("An asynchronous transaction holds at least one write.");
        }
    }

    /** @return its size in bytes: the UTF-8 bytes of its writes and their parameters */
    public long sizeInBytes() {
        return this.writes.stream().mapToLong(Write::sizeInBytes).sum();
    }

    /**
     * One write of the transaction.
     *
     * @param sql        the statement as the client sent it
     * @param parameters the text values of its bound parameters, in marker order, {@code null} for SQL {@code NULL}
     */
    public record Write(String sql, List<String> parameters) {
        /** Validates the write and copies its parameters, which may be {@code null}. */
        public Write {
            Objects.requireNonNull(sql, "sql must not be null");
            parameters = Collections.unmodifiableList(new ArrayList<>(parameters));
        }

        /** @param sql the statement, without parameters */
        public Write(final String sql) {
            this(sql, List.of());
        }

        long sizeInBytes() {
            return utf8(this.sql) + this.parameters.stream().filter(Objects::nonNull)
                    .mapToLong(Write::utf8).sum();
        }

        private static long utf8(final String text) {
            return text.getBytes(StandardCharsets.UTF_8).length;
        }
    }
}

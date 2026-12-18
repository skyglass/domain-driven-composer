package net.skycomposer.sgc.gateway.writeintake.domain;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * An asynchronous transaction the instance group remembers, one of the last 100,000 of all schemas, so a client can ask
 * for its outcome by its transaction ID or its idempotency key ({@code dom~known-transaction~1}).
 *
 * @param reference      its schema's reference
 * @param schema         its schema
 * @param position       its position in the schema's write log
 * @param transactionId  its ID, which the client was answered with
 * @param idempotencyKey its idempotency key, empty for none
 * @param role           the role that wrote it, empty when its batch was logged before roles were kept
 */
@ValueObject
public record KnownTransaction(String reference, String schema, long position, String transactionId,
        Optional<String> idempotencyKey, Optional<String> role) {
    /** Validates the transaction. */
    public KnownTransaction {
        Objects.requireNonNull(reference, "reference must not be null");
        Objects.requireNonNull(schema, "schema must not be null");
        Objects.requireNonNull(transactionId, "transactionId must not be null");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
        Objects.requireNonNull(role, "role must not be null");
    }

    /**
     * @param asked  the transaction ID or idempotency key the client asked for
     * @param role   the role the client's session runs as
     * @param usable the schemas the role may use
     * @return whether the client may see the transaction: only in a schema its role may use, by its transaction ID,
     *         which is unguessable, or by its key only when the client's role wrote it, since keys can be guessed
     */
    // [impl -> dsn~buffered-asynchronous-writes~1]
    public boolean visibleTo(final String asked, final String role, final Set<String> usable) {
        if (!usable.contains(this.schema)) {
            return false;
        }
        return this.transactionId.equals(asked)
                || this.idempotencyKey.filter(asked::equals).isPresent() && this.role.filter(role::equals).isPresent();
    }

    /**
     * @param asked a transaction ID or idempotency key
     * @return whether the transaction carries it, as its ID or its key
     */
    public boolean answers(final String asked) {
        return this.transactionId.equals(asked) || this.idempotencyKey.filter(asked::equals).isPresent();
    }
}

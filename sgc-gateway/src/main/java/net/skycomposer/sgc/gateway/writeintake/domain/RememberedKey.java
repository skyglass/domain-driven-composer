package net.skycomposer.sgc.gateway.writeintake.domain;

import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.annotation.ValueObject;

import net.skycomposer.sgc.errors.ErrorMessage;

/**
 * An idempotency key as a schema's write log remembers it: the ID of the first transaction that carried it, and that
 * transaction's digest ({@code dom~remembered-key~1}). Only the same transaction sent again is a resend.
 *
 * @param transactionId the ID of the first transaction with the key
 * @param digest        that transaction's digest, empty for a key remembered before digests were kept
 */
@ValueObject
public record RememberedKey(String transactionId, Optional<String> digest) {
    /** The SQLSTATE of a transaction under a key that belongs to another one. */
    public static final String KEY_IN_USE = "22023";

    /** Validates the key. */
    public RememberedKey {
        Objects.requireNonNull(transactionId, "transactionId must not be null");
        Objects.requireNonNull(digest, "digest must not be null");
    }

    /**
     * @param key     the idempotency key
     * @param schema  the schema whose log remembers it
     * @param offered the digest of the transaction that carries the key again, empty when it has none
     * @return empty when the transaction is a resend of the first one, which also holds when either digest is unknown;
     *         else the refusal, which names the key only
     */
    // [impl -> dsn~buffered-asynchronous-writes~1]
    public Optional<IntakeRefusal> refusal(final String key, final String schema, final Optional<String> offered) {
        if (this.digest.isEmpty() || offered.isEmpty() || this.digest.equals(offered)) {
            return Optional.empty();
        }
        return Optional.of(new IntakeRefusal("idempotency-key", key, KEY_IN_USE, ErrorMessage.error("E-SGC-131")
                .message("The idempotency key {{key}} of the schema {{schema}} belongs to another transaction: a "
                        + "resend must repeat the same statements, values, search path, and role.", key, schema)
                .mitigation("Send a new change with a new idempotency key; never resend a refused or changed "
                        + "transaction under the old key.")
                .toString()));
    }
}

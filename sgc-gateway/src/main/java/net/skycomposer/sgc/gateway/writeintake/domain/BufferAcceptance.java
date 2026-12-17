package net.skycomposer.sgc.gateway.writeintake.domain;

import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * What a client is answered for an asynchronous transaction once it is in its schema's write log (ADR-149, ADR-150).
 *
 * @param transactionId the transaction's ID in the write log; for a resend, the ID of the first transaction with its key
 * @param resend        whether it was a resend of an earlier key, which got the first answer again and added nothing
 * @param position      its position in its schema's log, which its session waits for to read it (ADR-180); for a
 *                      resend, the log's last position, which is not before the first transaction's
 * @param refusal       why a transaction under a remembered key was refused, because it is not the first one
 *                      ({@code dom~remembered-key~1}); it then added nothing, like a resend
 */
@ValueObject
public record BufferAcceptance(String transactionId, boolean resend, long position, Optional<IntakeRefusal> refusal) {
    /** Validates the acceptance. */
    public BufferAcceptance {
        Objects.requireNonNull(transactionId, "transactionId must not be null");
        Objects.requireNonNull(refusal, "refusal must not be null");
    }

    /**
     * An acceptance of a transaction in the log, or of a resend.
     *
     * @param transactionId the transaction's ID in the write log
     * @param resend        whether it was a resend of an earlier key
     * @param position      its position in its schema's log
     */
    public BufferAcceptance(final String transactionId, final boolean resend, final long position) {
        this(transactionId, resend, position, Optional.empty());
    }

    /**
     * @param firstTransactionId the ID of the first transaction with the key, which the client is never told
     * @param position           the log's last position
     * @param refusal            the refusal
     * @return a transaction refused under a remembered key, which added nothing
     */
    public static BufferAcceptance refused(final String firstTransactionId, final long position,
            final IntakeRefusal refusal) {
        return new BufferAcceptance(firstTransactionId, true, position, Optional.of(refusal));
    }

    /**
     * An acceptance whose position nobody waits for.
     *
     * @param transactionId the transaction's ID in the write log
     * @param resend        whether it was a resend of an earlier key
     */
    public BufferAcceptance(final String transactionId, final boolean resend) {
        this(transactionId, resend, 0);
    }
}

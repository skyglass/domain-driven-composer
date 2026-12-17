package net.skycomposer.sgc.gateway.writeintake.domain;

import java.util.Objects;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * What a client is answered for an asynchronous transaction once it is in its schema's write log (ADR-149, ADR-150).
 *
 * @param transactionId the transaction's ID in the write log; for a resend, the ID of the first transaction with its key
 * @param resend        whether it was a resend of an earlier key, which got the first answer again and added nothing
 * @param position      its position in its schema's log, which its session waits for to read it (ADR-180); for a
 *                      resend, the log's last position, which is not before the first transaction's
 */
@ValueObject
public record BufferAcceptance(String transactionId, boolean resend, long position) {
    /** Validates the acceptance. */
    public BufferAcceptance {
        Objects.requireNonNull(transactionId, "transactionId must not be null");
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

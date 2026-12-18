package net.skycomposer.sgc.gateway.logapply.domain;

import java.util.Objects;

import org.jmolecules.ddd.annotation.ValueObject;

import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.gateway.DeadLetterNotices;

/**
 * An asynchronous transaction the database refused at apply: it was rolled back to its savepoint and kept, with its
 * SQLSTATE and the database's message, in the apply schema's dead letters, while the rest of its batch was applied.
 *
 * @param reference     the schema's reference
 * @param schema        the buffered schema
 * @param position      its position in the schema's log
 * @param transactionId its ID, which the client got with its answer
 * @param sqlState      the database's SQLSTATE
 */
@ValueObject
public record BufferedDeadLetter(String reference, String schema, long position, String transactionId,
        String sqlState) {

    /** Validates the dead letter. */
    public BufferedDeadLetter {
        Objects.requireNonNull(reference, "reference must not be null");
        Objects.requireNonNull(schema, "schema must not be null");
        Objects.requireNonNull(transactionId, "transactionId must not be null");
        Objects.requireNonNull(sqlState, "sqlState must not be null");
    }

    /** @return the warning an operator reads, without the database's message, which may hold the client's values */
    public String warning() {
        return ErrorMessage.warning(DeadLetterNotices.WARNING_CODE)
                .message("The asynchronous transaction {{transaction}} at position {{position}} of schema {{schema}} "
                        + "of reference {{reference}} was refused at apply with SQLSTATE {{state}} and kept as a dead "
                        + "letter.", this.transactionId, this.position, this.schema, this.reference, this.sqlState)
                .mitigation("Read its writes and the database's message in the apply schema's table dead_letter, fix "
                        + "the cause, and write it again.")
                .toString();
    }
}

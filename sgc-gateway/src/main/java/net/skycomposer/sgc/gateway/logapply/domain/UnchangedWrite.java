package net.skycomposer.sgc.gateway.logapply.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import java.util.Objects;
import org.jmolecules.ddd.annotation.ValueObject;
import net.skycomposer.sgc.errors.ErrorMessage;

/**
 * An applied asynchronous transaction with a statement that changed no row: a signal of a lost update, never a
 * refusal, since the client was answered before the apply ({@code dom~unchanged-write~1}).
 *
 * @param schema              the buffered schema
 * @param transactionId       its ID, which the client got with its answer
 * @param idempotencyKey      the client's key, empty for none
 * @param unchangedStatements the numbers, from 1, of its statements that changed no row, at least one
 */
@ValueObject
public record UnchangedWrite(String schema, String transactionId, Optional<String> idempotencyKey,
        List<Integer> unchangedStatements) {
    /** Validates the unchanged write and copies its statements. */
    public UnchangedWrite {
        Objects.requireNonNull(schema, "schema must not be null");
        Objects.requireNonNull(transactionId, "transactionId must not be null");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
        unchangedStatements = List.copyOf(unchangedStatements);
        if (unchangedStatements.isEmpty()) {
            throw new IllegalArgumentException("An unchanged write has a statement that changed no row.");
        }
    }

    /**
     * @param schema         the buffered schema
     * @param transactionId  the transaction's ID
     * @param idempotencyKey the client's key, empty for none
     * @param applied        whether it was applied, not kept as a dead letter
     * @param rowCounts      the rows each of its statements changed, in order
     * @return the unchanged write, empty when it was not applied or every statement changed a row
     */
    // [impl -> dsn~batched-apply-isolates-a-failing-transaction~1]
    public static Optional<UnchangedWrite> of(final String schema, final String transactionId,
            final Optional<String> idempotencyKey, final boolean applied, final List<Long> rowCounts) {
        final List<Integer> unchanged = new ArrayList<>();
        for (int index = 0; applied && index < rowCounts.size(); ++index) {
            if (rowCounts.get(index) == 0) {
                unchanged.add(index + 1);
            }
        }
        return unchanged.isEmpty() ? Optional.empty()
                : Optional.of(new UnchangedWrite(schema, transactionId, idempotencyKey, unchanged));
    }

    /** @return the warning an operator reads, without the statements' values */
    public String warning() {
        return ErrorMessage.warning("W-SGC-132")
                .message("The asynchronous transaction {{transaction}} with the idempotency key {{key}} of schema "
                        + "{{schema}} changed no row in its statements {{statements}}.", this.transactionId,
                        this.idempotencyKey.orElse("none"), this.schema, this.unchangedStatements.toString())
                .mitigation("When another write changed the row first, the update is lost: guard the row by a "
                        + "version column, or write synchronously when the row count matters. A statement meant to "
                        + "change nothing needs nothing.")
                .toString();
    }
}

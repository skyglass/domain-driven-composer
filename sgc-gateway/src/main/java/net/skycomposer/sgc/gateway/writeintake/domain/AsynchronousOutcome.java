package net.skycomposer.sgc.gateway.writeintake.domain;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.annotation.ValueObject;

import net.skycomposer.sgc.gateway.DeadLetterNotices;

/**
 * The outcome of an asynchronous transaction as a client sees it ({@code dom~asynchronous-outcome~1}): buffered while
 * its schema's log is not applied up to it, applied with the row count of each statement, applied without row counts
 * when the apply's record of it is no longer kept, or a dead letter with its SQLSTATE and the error code its session is
 * told, never the database's message.
 *
 * @param schema        the transaction's schema
 * @param position      its position in the schema's write log
 * @param transactionId its ID
 * @param state         its state
 * @param rowCounts     the row count of each statement, empty when none are known
 * @param sqlState      a dead letter's SQLSTATE
 * @param errorCode     a dead letter's error code
 */
@ValueObject
public record AsynchronousOutcome(String schema, long position, String transactionId, State state,
        List<Long> rowCounts, Optional<String> sqlState, Optional<String> errorCode) {
    /** The error code a dead letter's session is told. */
    public static final String DEAD_LETTER_CODE = DeadLetterNotices.WARNING_CODE;
    /** The error code of a dead letter whose deadline passed before its apply. */
    public static final String DEADLINE_CODE = DeadLetterNotices.DEADLINE_CODE;

    /** Validates the outcome. */
    public AsynchronousOutcome {
        Objects.requireNonNull(schema, "schema must not be null");
        Objects.requireNonNull(transactionId, "transactionId must not be null");
        Objects.requireNonNull(state, "state must not be null");
        rowCounts = List.copyOf(rowCounts);
        Objects.requireNonNull(sqlState, "sqlState must not be null");
        Objects.requireNonNull(errorCode, "errorCode must not be null");
    }

    /** The state of an asynchronous transaction. */
    public enum State {
        /** Taken into the write log, not applied yet. */
        BUFFERED("buffered"),
        /** Committed in the database. */
        APPLIED("applied"),
        /** Refused by the database at apply, kept as a dead letter. */
        DEAD_LETTER("dead letter");

        private final String text;

        State(final String text) {
            this.text = text;
        }

        /** @return the state as the client reads it */
        public String text() {
            return this.text;
        }
    }

    /**
     * @param transaction     the remembered transaction
     * @param appliedPosition the position up to which its schema's log is applied
     * @param recorded        what the apply recorded of it, empty when that is no longer kept or it is not applied
     * @return its outcome
     */
    // [impl -> dsn~buffered-asynchronous-writes~1]
    public static AsynchronousOutcome of(final KnownTransaction transaction, final long appliedPosition,
            final Optional<RecordedOutcome> recorded) {
        if (recorded.isPresent() && recorded.get().sqlState().isPresent()) {
            return new AsynchronousOutcome(transaction.schema(), transaction.position(), transaction.transactionId(),
                    State.DEAD_LETTER, List.of(), recorded.get().sqlState(), Optional.of(recorded.get().sqlState()
                            .filter(DeadLetterNotices.DEADLINE_SQLSTATE::equals).map(deadline -> DEADLINE_CODE)
                            .orElse(DEAD_LETTER_CODE)));
        }
        if (recorded.isPresent() || transaction.position() <= appliedPosition) {
            return new AsynchronousOutcome(transaction.schema(), transaction.position(), transaction.transactionId(),
                    State.APPLIED, recorded.map(RecordedOutcome::rowCounts).orElse(List.of()), Optional.empty(),
                    Optional.empty());
        }
        return new AsynchronousOutcome(transaction.schema(), transaction.position(), transaction.transactionId(),
                State.BUFFERED, List.of(), Optional.empty(), Optional.empty());
    }
}

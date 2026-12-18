package net.skycomposer.sgc.gateway.writeintake.domain;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * What the apply recorded of a transaction with its commit: the row count of each statement, or a dead letter's
 * SQLSTATE; never the database's message, which may hold values.
 *
 * @param rowCounts the row count of each statement, in order; empty for a dead letter
 * @param sqlState  the dead letter's SQLSTATE, empty when the transaction was applied
 */
@ValueObject
public record RecordedOutcome(List<Long> rowCounts, Optional<String> sqlState) {
    /** Copies the row counts. */
    public RecordedOutcome {
        rowCounts = List.copyOf(rowCounts);
        Objects.requireNonNull(sqlState, "sqlState must not be null");
    }
}

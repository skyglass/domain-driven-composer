package io.github.skyglass.ddc.database.spi;

/** What a statement gave back: rows to fetch, or the number of rows it changed. */
public sealed interface StatementResult {
    /** @param rows the rows, to fetch in chunks and close */
    record Rows(ResultRows rows) implements StatementResult {
    }

    /** @param count the number of rows the statement changed, 0 for a statement that changes none */
    record UpdateCount(long count) implements StatementResult {
    }
}

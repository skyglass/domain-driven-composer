package io.github.skyglass.ddc.gateway.intake.application.service;

import java.util.List;

import io.github.skyglass.ddc.database.spi.ResultColumn;

/** What a statement of the gateway's WebSocket protocol answers (ADR-152). */
public sealed interface NeutralResult {
    /**
     * A result's columns and one chunk of its rows.
     *
     * @param handle  the handle by which the client fetches the rest, {@code 0} when nothing is left
     * @param columns the result's columns
     * @param rows    the chunk's rows, in order
     * @param more    whether rows are left to fetch
     */
    record ResultSet(int handle, List<ResultColumn> columns, List<List<Object>> rows, boolean more)
            implements NeutralResult {
        /** Keeps the columns and rows unchangeable. */
        public ResultSet {
            columns = List.copyOf(columns);
            rows = List.copyOf(rows);
        }
    }

    /** @param count the rows a statement changed */
    record RowCount(long count) implements NeutralResult {
    }

    /** @param counts the rows each statement of a batch changed, in order */
    record RowCounts(List<Long> counts) implements NeutralResult {
        /** Keeps the counts unchangeable. */
        public RowCounts {
            counts = List.copyOf(counts);
        }
    }
}

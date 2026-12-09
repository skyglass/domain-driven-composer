package io.github.skyglass.ddc.database.spi;

import java.util.List;

/**
 * The gateway's answer to one of its own statements, which the plugin writes in the database's protocol (ADR-66): a
 * completed command, rows, or a refusal with its SQLSTATE.
 */
public sealed interface GatewayAnswer {
    /**
     * A completed command without rows.
     *
     * @param commandTag the command's tag, such as {@code CREATE GATEWAY SCHEMA}
     */
    record Completed(String commandTag) implements GatewayAnswer {
    }

    /**
     * Rows of text values, in the order of their columns.
     *
     * @param columns    the columns' names
     * @param rows       the rows, each with one value per column, {@code null} for none
     * @param commandTag the command's tag, such as {@code SHOW}
     */
    record Rows(List<String> columns, List<List<String>> rows, String commandTag) implements GatewayAnswer {
        /**
         * @param columns    the columns' names
         * @param rows       the rows
         * @param commandTag the command's tag
         */
        public Rows {
            columns = List.copyOf(columns);
            rows = List.copyOf(rows);
        }
    }

    /**
     * A refused statement, which the client sees as the database's error.
     *
     * @param sqlState the SQLSTATE
     * @param message  the message with the gateway's error code and mitigation
     */
    record Refused(String sqlState, String message) implements GatewayAnswer {
    }
}

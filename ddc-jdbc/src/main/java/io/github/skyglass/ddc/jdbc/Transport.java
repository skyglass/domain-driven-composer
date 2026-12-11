package io.github.skyglass.ddc.jdbc;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Sends commands of the gateway's protocol and hands each answer to its command, in the order the commands went out.
 * Several commands may be under way at once, so that a statement can be cancelled from another thread while it runs.
 */
interface Transport extends AutoCloseable {
    /**
     * @param command the command, such as {@code {"command":"execute","sqlText":"..."}}
     * @return its answer, with the status {@code ok} or {@code error}; it fails with a {@link NotSent} when the
     *         command never left, and with another cause when the connection was lost after it was sent
     */
    CompletableFuture<JsonNode> send(ObjectNode command);

    /** @return whether the connection is still open */
    boolean isOpen();

    @Override
    void close();

    /** The cause of a command that never left, because the connection was already lost: sending it again is safe. */
    final class NotSent extends IOException {
        private static final long serialVersionUID = 1L;

        /** @param cause what ended the connection */
        NotSent(final Throwable cause) {
            super("The command was not sent: " + cause.getMessage(), cause);
        }
    }

    /** The cause of a command whose session the gateway ended, such as a refused login, with the gateway's SQLSTATE. */
    final class SessionEnded extends IOException {
        private static final long serialVersionUID = 1L;
        private final String sqlState;

        /**
         * @param sqlState the SQLSTATE the gateway gave
         * @param text     the gateway's message
         */
        SessionEnded(final String sqlState, final String text) {
            super(text);
            this.sqlState = sqlState;
        }

        /** @return the SQLSTATE the gateway gave */
        String sqlState() {
            return this.sqlState;
        }
    }
}

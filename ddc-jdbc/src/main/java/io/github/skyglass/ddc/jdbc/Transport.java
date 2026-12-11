package io.github.skyglass.ddc.jdbc;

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
     * @return its answer, with the status {@code ok} or {@code error}; it fails when the connection is lost
     */
    CompletableFuture<JsonNode> send(ObjectNode command);

    /** @return whether the connection is still open */
    boolean isOpen();

    @Override
    void close();
}

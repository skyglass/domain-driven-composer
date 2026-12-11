package io.github.skyglass.ddc.jdbc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** A stand-in of the gateway: it answers each command with the next scripted answer and records what it got. */
final class ScriptedTransport implements Transport {
    private final Deque<JsonNode> answers = new ArrayDeque<>();
    private final List<JsonNode> sent = new ArrayList<>();
    private boolean open = true;

    /**
     * @param data the {@code responseData} of the next answer, or {@code null} for none
     * @return this
     */
    ScriptedTransport ok(final String data) {
        final ObjectNode answer = Json.MAPPER.createObjectNode().put("status", "ok");
        if (data != null) {
            answer.set("responseData", Json.MAPPER.readTree(data));
        }
        this.answers.add(answer);
        return this;
    }

    /** @return this, with the login's answer next */
    ScriptedTransport loggedIn() {
        return ok("{\"protocolVersion\":1,\"provider\":\"postgresql\",\"sessionId\":\"s-1\"}");
    }

    ScriptedTransport error(final String sqlState, final String text) {
        final ObjectNode answer = Json.MAPPER.createObjectNode().put("status", "error");
        answer.putObject("exception").put("sqlState", sqlState).put("text", text);
        this.answers.add(answer);
        return this;
    }

    List<JsonNode> sent() {
        return this.sent;
    }

    JsonNode last() {
        return this.sent.get(this.sent.size() - 1);
    }

    @Override
    public synchronized CompletableFuture<JsonNode> send(final ObjectNode command) {
        this.sent.add(command.deepCopy());
        if (!this.open) {
            return CompletableFuture.failedFuture(new IllegalStateException("closed"));
        }
        final JsonNode answer = this.answers.poll();
        return answer == null ? CompletableFuture.failedFuture(new IllegalStateException("no answer scripted for "
                + command)) : CompletableFuture.completedFuture(answer);
    }

    @Override
    public boolean isOpen() {
        return this.open;
    }

    @Override
    public void close() {
        this.open = false;
    }
}

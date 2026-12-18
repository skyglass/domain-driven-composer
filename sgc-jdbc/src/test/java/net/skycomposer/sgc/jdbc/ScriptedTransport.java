package net.skycomposer.sgc.jdbc;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** A stand-in of the gateway: it answers each command with the next scripted answer and records what it got. */
final class ScriptedTransport implements Transport {
    private static final JsonNode LOST = Json.MAPPER.createObjectNode().put("scripted", "lost");
    private static final JsonNode NOT_SENT = Json.MAPPER.createObjectNode().put("scripted", "notSent");
    private static final JsonNode SILENT = Json.MAPPER.createObjectNode().put("scripted", "silent");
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

    /**
     * @param data     the {@code responseData} of the next answer, or {@code null} for none
     * @param warnings the warnings the gateway sends with it
     * @return this
     */
    ScriptedTransport warned(final String data, final String... warnings) {
        ok(data);
        final ObjectNode answer = (ObjectNode) this.answers.peekLast();
        final tools.jackson.databind.node.ArrayNode texts = answer.putArray("warnings");
        for (final String warning : warnings) {
            texts.add(warning);
        }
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

    /** @return this, with the connection lost after the next command was sent */
    ScriptedTransport lost() {
        this.answers.add(LOST);
        return this;
    }

    /**
     * @param sqlState the gateway's SQLSTATE
     * @param text     the gateway's message
     * @return this, with the gateway ending the session instead of answering the next command
     */
    ScriptedTransport ended(final String sqlState, final String text) {
        this.answers.add(Json.MAPPER.createObjectNode().put("scripted", "ended").put("sqlState", sqlState)
                .put("text", text));
        return this;
    }

    /** @return this, with no answer ever to the next command */
    ScriptedTransport silent() {
        this.answers.add(SILENT);
        return this;
    }

    /** @return this, with the connection lost before the next command could leave */
    ScriptedTransport notSent() {
        this.answers.add(NOT_SENT);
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
            return CompletableFuture.failedFuture(new NotSent(new IllegalStateException("closed")));
        }
        final JsonNode answer = this.answers.poll();
        if (answer != null && "ended".equals(answer.path("scripted").asString(""))) {
            this.open = false;
            return CompletableFuture.failedFuture(new SessionEnded(answer.path("sqlState").asString(),
                    answer.path("text").asString()));
        }
        if (answer == SILENT) {
            return new CompletableFuture<>();
        }
        if (answer == LOST || answer == NOT_SENT) {
            this.open = false;
            final IOException dropped = new IOException("dropped");
            return CompletableFuture.failedFuture(answer == LOST ? dropped : new NotSent(dropped));
        }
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

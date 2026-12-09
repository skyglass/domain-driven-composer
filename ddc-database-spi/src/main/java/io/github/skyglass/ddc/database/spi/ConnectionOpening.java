package io.github.skyglass.ddc.database.spi;

import java.util.Arrays;
import java.util.Objects;

/**
 * What the first bytes of a client connection ask for, as the database's plugin reads them (ADR-57): the gateway's
 * connector answers, starts TLS, or hands the connection to the plugin, so that the plugin needs no network server.
 *
 * @param step     what the connector does next
 * @param consumed how many of the bytes read so far the step uses up; the rest go to the next step
 * @param answer   the bytes the connector sends to the client before the next step, possibly none
 */
public record ConnectionOpening(Step step, int consumed, byte[] answer) {
    /** What the connector does with a connection's first bytes. */
    public enum Step {
        /** Reads more bytes and asks again. */
        MORE_BYTES,
        /** Sends the answer, drops the consumed bytes, and asks again with the next ones. */
        ANSWER_AND_ASK_AGAIN,
        /** Sends the answer, drops the consumed bytes, and starts TLS. */
        ANSWER_AND_START_TLS,
        /** The bytes are a TLS handshake: starts TLS with them. */
        START_TLS,
        /** Hands the unencrypted connection, with its bytes, to the plugin. */
        SERVE_UNENCRYPTED
    }

    /**
     * @param step     what the connector does next
     * @param consumed how many bytes the step uses up
     * @param answer   the bytes to send to the client first
     */
    public ConnectionOpening {
        answer = answer.clone();
    }

    /** @return the bytes the connector sends to the client before the next step */
    @Override
    public byte[] answer() {
        return this.answer.clone();
    }

    @Override
    public boolean equals(final Object other) {
        return other instanceof ConnectionOpening(final Step otherStep, final int otherConsumed,
                final byte[] otherAnswer) && this.step == otherStep && this.consumed == otherConsumed
                && Arrays.equals(this.answer, otherAnswer);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.step, this.consumed, Arrays.hashCode(this.answer));
    }

    @Override
    public String toString() {
        return "ConnectionOpening[step=" + this.step + ", consumed=" + this.consumed + ", answer="
                + Arrays.toString(this.answer) + "]";
    }

    /** @return the opening that waits for more bytes */
    public static ConnectionOpening moreBytes() {
        return new ConnectionOpening(Step.MORE_BYTES, 0, new byte[0]);
    }
}

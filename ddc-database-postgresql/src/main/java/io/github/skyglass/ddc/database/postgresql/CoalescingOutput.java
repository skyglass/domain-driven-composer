package io.github.skyglass.ddc.database.postgresql;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.function.IntSupplier;

/**
 * One side of a relayed session that sends what it holds when the relay has nothing more to pass on: a flush sends
 * only once the other side has no bytes waiting, or once a full buffer is held, so that the rows of a large result or
 * the messages of a batch leave in a few writes instead of one write each.
 */
final class CoalescingOutput extends OutputStream {
    static final int LIMIT = 64 * 1024;

    private final OutputStream out;
    private final IntSupplier waiting;
    private final ByteArrayOutputStream held = new ByteArrayOutputStream();

    /**
     * @param out     the side to write to
     * @param waiting how many bytes the other side has waiting, which the relay passes on next
     */
    CoalescingOutput(final OutputStream out, final IntSupplier waiting) {
        this.out = out;
        this.waiting = waiting;
    }

    @Override
    public synchronized void write(final int value) {
        this.held.write(value);
    }

    @Override
    public synchronized void write(final byte[] bytes, final int offset, final int length) {
        this.held.write(bytes, offset, length);
    }

    /** Sends what it holds, unless more is waiting to be passed on and the buffer is not yet full. */
    @Override
    public synchronized void flush() throws IOException {
        if (this.held.size() >= LIMIT || this.waiting.getAsInt() <= 0) {
            send();
        }
    }

    /**
     * Sends what it holds now, before the relay waits for an answer to it.
     *
     * @throws IOException if the side fails
     */
    synchronized void send() throws IOException {
        if (this.held.size() > 0) {
            this.held.writeTo(this.out);
            this.held.reset();
        }
        this.out.flush();
    }

    @Override
    public synchronized void close() throws IOException {
        try {
            send();
        } finally {
            this.out.close();
        }
    }

    /** @return how many bytes a stream has waiting, or none when it cannot tell */
    static int waiting(final java.io.InputStream input) {
        try {
            return input.available();
        } catch (final IOException _) {
            return 0;
        }
    }
}

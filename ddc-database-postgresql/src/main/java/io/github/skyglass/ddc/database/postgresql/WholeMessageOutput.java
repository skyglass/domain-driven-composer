package io.github.skyglass.ddc.database.postgresql;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * The client's side of a session, written whole: the gateway may end a session from another thread while the relay
 * writes, so each write goes out complete and flushed before the next begins, never interleaved with another message.
 * {@link PostgresqlMessage} writes each message, or each group of messages, in one write.
 */
final class WholeMessageOutput extends FilterOutputStream {
    /** @param output the side to write to */
    WholeMessageOutput(final OutputStream output) {
        super(output);
    }

    @Override
    public synchronized void write(final byte[] bytes, final int offset, final int length) throws IOException {
        this.out.write(bytes, offset, length);
        this.out.flush();
    }

    @Override
    public synchronized void write(final int value) throws IOException {
        this.out.write(value);
    }

    @Override
    public synchronized void flush() throws IOException {
        this.out.flush();
    }
}

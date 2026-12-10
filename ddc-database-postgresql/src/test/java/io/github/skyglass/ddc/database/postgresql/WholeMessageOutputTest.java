package io.github.skyglass.ddc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

/** The client's side of a session, written whole from two threads. */
class WholeMessageOutputTest {
    @Test
    void flushesEachWriteAndKeepsSingleBytes() throws IOException {
        final AtomicInteger flushes = new AtomicInteger();
        final ByteArrayOutputStream written = new ByteArrayOutputStream() {
            @Override
            public void flush() {
                flushes.incrementAndGet();
            }
        };
        try (WholeMessageOutput output = new WholeMessageOutput(written)) {
            output.write(new byte[] { 1, 2, 3 });
            output.write(4);
            output.flush();
        }
        assertThat(written.toByteArray()).containsExactly(1, 2, 3, 4);
        assertThat(flushes.get()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void neverInterleavesTwoThreadsMessages() throws Exception {
        final ByteArrayOutputStream written = new ByteArrayOutputStream();
        final WholeMessageOutput output = new WholeMessageOutput(written);
        final List<Thread> writers = new ArrayList<>();
        for (final byte value : new byte[] { 'a', 'b' }) {
            final byte[] message = new byte[4096];
            java.util.Arrays.fill(message, value);
            writers.add(Thread.ofVirtual().start(() -> {
                for (int i = 0; i < 50; i++) {
                    try {
                        output.write(message);
                    } catch (final IOException exception) {
                        throw new IllegalStateException(exception);
                    }
                }
            }));
        }
        for (final Thread writer : writers) {
            writer.join();
        }
        final byte[] all = written.toByteArray();
        assertThat(all).hasSize(2 * 50 * 4096);
        for (int start = 0; start < all.length; start += 4096) {
            for (int i = start; i < start + 4096; i++) {
                assertThat(all[i]).isEqualTo(all[start]);
            }
        }
    }
}

package io.github.skyglass.ddc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class CoalescingOutputTest {
    private final ByteArrayOutputStream sent = new ByteArrayOutputStream();
    private final AtomicInteger waiting = new AtomicInteger();
    private final CoalescingOutput output = new CoalescingOutput(this.sent, this.waiting::get);

    @Test
    void holdsWhatItWritesWhileMoreIsWaiting() throws IOException {
        this.waiting.set(5);
        this.output.write(new byte[] { 1, 2 }, 0, 2);
        this.output.flush();
        assertThat(this.sent.size()).isZero();
        this.waiting.set(0);
        this.output.write(3);
        this.output.flush();
        assertThat(this.sent.toByteArray()).containsExactly(1, 2, 3);
    }

    @Test
    void sendsAFullBufferEvenWhileMoreIsWaiting() throws IOException {
        this.waiting.set(1);
        this.output.write(new byte[CoalescingOutput.LIMIT], 0, CoalescingOutput.LIMIT);
        this.output.flush();
        assertThat(this.sent.size()).isEqualTo(CoalescingOutput.LIMIT);
    }

    @Test
    void sendsWhenAskedAndWhenClosed() throws IOException {
        this.waiting.set(1);
        this.output.write(1);
        this.output.send();
        assertThat(this.sent.size()).isEqualTo(1);
        this.output.write(2);
        this.output.close();
        assertThat(this.sent.toByteArray()).containsExactly(1, 2);
    }

    @Test
    void countsNothingWaitingWhenAStreamCannotTell() {
        assertThat(CoalescingOutput.waiting(new ByteArrayInputStream(new byte[3]))).isEqualTo(3);
        assertThat(CoalescingOutput.waiting(new InputStream() {
            @Override
            public int read() {
                return -1;
            }

            @Override
            public int available() throws IOException {
                throw new IOException("closed");
            }
        })).isZero();
    }
}

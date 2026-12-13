package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.UncheckedIOException;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.gateway.operations.domain.GroupEntry;

class EntryCodecTest {
    @Test
    void decodesWhatItEncodes() {
        final GroupEntry entry = new GroupEntry("stream-versions", "batch-7", new byte[] { 1, 2, 3 });
        assertThat(EntryCodec.decode(EntryCodec.encode(entry))).isEqualTo(entry);
    }

    @Test
    void refusesAnUnknownFormat() {
        assertThatIllegalStateException().isThrownBy(() -> EntryCodec.decode(new byte[] { 9 }))
                .withMessageContaining("unknown format 9");
    }

    @Test
    void refusesATruncatedEntry() {
        assertThatThrownBy(() -> EntryCodec.decode(new byte[] { 1 })).isInstanceOf(UncheckedIOException.class);
    }

    @Test
    void answersWithTheTerm() {
        assertThat(EntryCodec.committedTerm(EntryCodec.committed(42))).isEqualTo(42);
    }
}

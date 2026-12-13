package io.github.skyglass.ddc.gateway.operations.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GroupEntryTest {
    @Test
    void comparesItsMetadataByContentAndKeepsItsOwnCopy() {
        final byte[] metadata = { 1, 2, 3 };
        final GroupEntry entry = new GroupEntry("kind", "key", metadata);
        metadata[0] = 9;
        assertThat(entry).isEqualTo(new GroupEntry("kind", "key", new byte[] { 1, 2, 3 }))
                .hasSameHashCodeAs(new GroupEntry("kind", "key", new byte[] { 1, 2, 3 }))
                .isNotEqualTo(new GroupEntry("kind", "other", new byte[] { 1, 2, 3 }))
                .isNotEqualTo(new GroupEntry("other", "key", new byte[] { 1, 2, 3 })).isNotEqualTo("key");
        entry.metadata()[1] = 9;
        assertThat(entry.metadata()).containsExactly(1, 2, 3);
    }

    @Test
    void showsItsSizeButNotItsMetadata() {
        assertThat(new GroupEntry("stream-versions", "batch-1", new byte[] { 's', 'e', 'c' }))
                .hasToString("GroupEntry[kind=stream-versions, idempotencyKey=batch-1, metadata=3 bytes]");
    }
}

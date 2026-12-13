package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.skyglass.ddc.gateway.operations.application.port.EntryApplier;
import io.github.skyglass.ddc.gateway.operations.domain.GroupEntry;
import io.github.skyglass.ddc.storage.FileSystemObjectStorage;
import io.github.skyglass.ddc.storage.ObjectStorage;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;

/**
 * The entries carry only object keys, and every peer's applier reads the objects from object storage itself (ADR-196,
 * ADR-204): the followers reach the leader's state, and an entry stays the same size however large its object is.
 */
class InstanceGroupObjectReadingTest {
    private static final String KIND = "intake-objects";
    private static final int OBJECT_BYTES = 256 << 10;

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void everyPeerReadsTheReferencedObjectsAndReachesTheSameState(@TempDir final Path directory) {
        final ObjectStorage storage = new FileSystemObjectStorage(directory.resolve("bucket"));
        final List<String> expected = new ArrayList<>();
        for (int number = 1; number <= 3; ++number) {
            final byte[] content = new byte[OBJECT_BYTES];
            Arrays.fill(content, (byte) number);
            storage.create("intake/gw-1/1/" + number, content);
            expected.add(digest(content));
        }
        try (InstanceGroupPeers peers = InstanceGroupPeers.of(directory.resolve("peers"), 3,
                TestCertificateAuthority.instances()).with(() -> new ObjectReadingApplier(storage))) {
            peers.startAll();
            final String leader = peers.awaitLeader(Duration.ofSeconds(10)).orElseThrow();
            final String follower = peers.ids().stream().filter(id -> !id.equals(leader)).findFirst().orElseThrow();
            for (int number = 1; number <= 3; ++number) {
                final byte[] key = ("intake/gw-1/1/" + number).getBytes(StandardCharsets.UTF_8);
                assertThat(key.length).isLessThan(GroupEntry.MAX_METADATA_BYTES).isLessThan(OBJECT_BYTES);
                peers.propose(follower, KIND, "object-" + number, key).join();
            }
            for (final String id : peers.ids()) {
                final ObjectReadingApplier applier = (ObjectReadingApplier) peers.applier(id);
                assertThat(InstanceGroupPeers.await(() -> applier.digests().size() == 3, Duration.ofSeconds(10)))
                        .isTrue();
                assertThat(applier.digests()).as("the state of %s", id).isEqualTo(expected);
            }
        }
    }

    private static String digest(final byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (final NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** Applies an entry by reading the object it names, as a follower rebuilds stream versions from intake objects. */
    private static final class ObjectReadingApplier implements EntryApplier {
        private final ObjectStorage storage;
        private final List<String> digests = new ArrayList<>();

        ObjectReadingApplier(final ObjectStorage storage) {
            this.storage = storage;
        }

        @Override
        public String kind() {
            return KIND;
        }

        @Override
        public synchronized void apply(final long index, final GroupEntry entry) {
            final String key = new String(entry.metadata(), StandardCharsets.UTF_8);
            this.digests.add(digest(this.storage.read(key).orElseThrow()));
        }

        @Override
        public synchronized byte[] snapshot() {
            return String.join("\n", this.digests).getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public synchronized void restore(final byte[] snapshot) {
            this.digests.clear();
            final String text = new String(snapshot, StandardCharsets.UTF_8);
            if (!text.isEmpty()) {
                this.digests.addAll(List.of(text.split("\n")));
            }
        }

        synchronized List<String> digests() {
            return List.copyOf(this.digests);
        }
    }
}

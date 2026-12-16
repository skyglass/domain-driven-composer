package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.skycomposer.sgc.gateway.InstanceGroupEntries;
import net.skycomposer.sgc.gateway.LeaderJobFailure;
import net.skycomposer.sgc.storage.FileSystemObjectStorage;
import net.skycomposer.sgc.storage.ObjectStorage;
import net.skycomposer.sgc.storage.ObjectStorageUnavailableException;

class ClaimedObjectStorageTest {
    private static final Duration WAIT = Duration.ofMillis(200);

    /** A group of one instance that applies every proposal to the installation at once, or never. */
    private record Group(WriteLogInstallation installation, boolean applies, AtomicLong index)
            implements InstanceGroupEntries {
        @Override
        public String instanceId() {
            return "gw-1";
        }

        @Override
        public long term() {
            return 1;
        }

        @Override
        public CompletableFuture<Long> propose(final String kind, final String idempotencyKey, final byte[] metadata) {
            final long next = this.index.incrementAndGet();
            if (this.applies) {
                this.installation.apply(next, metadata);
            }
            return CompletableFuture.completedFuture(next);
        }
    }

    private static WriteLogInstallation installation(final boolean applies) {
        final WriteLogInstallation[] installation = new WriteLogInstallation[1];
        installation[0] = new WriteLogInstallation(() -> new Group(installation[0], applies, new AtomicLong()), WAIT);
        return installation[0];
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void keepsEveryKeyUnderThePrefixItClaimedAndAddsTheMissingSlash(@TempDir final Path bucket) {
        final FileSystemObjectStorage storage = new FileSystemObjectStorage(bucket);
        final ClaimedObjectStorage claimed = new ClaimedObjectStorage(storage, "bank-a", installation(true));

        assertThat(claimed.create("intake/gw-1/1/1", new byte[] { 1 })).isEqualTo(ObjectStorage.CreateOutcome.CREATED);

        assertThat(storage.list("bank-a/intake/")).containsExactly("bank-a/intake/gw-1/1/1");
        assertThat(storage.read("bank-a/installation")).isPresent();
        assertThat(claimed.list("intake/")).containsExactly("intake/gw-1/1/1");
        assertThat(claimed.read("intake/gw-1/1/1")).hasValueSatisfying(bytes -> assertThat(bytes).containsExactly(1));
        claimed.delete("intake/gw-1/1/1");
        assertThat(claimed.list("intake/")).isEmpty();
        assertThat(claimed.checkBucket()).isEqualTo(storage.checkBucket());
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void refusesEveryCallOnAPrefixAnotherInstallationClaimedAndUsesItsOwnBesideIt(@TempDir final Path bucket) {
        final FileSystemObjectStorage storage = new FileSystemObjectStorage(bucket);
        final ClaimedObjectStorage first = new ClaimedObjectStorage(storage, "", installation(true));
        final ClaimedObjectStorage second = new ClaimedObjectStorage(storage, "", installation(true));
        first.create("intake/gw-1/1/1", new byte[] { 1 });

        assertThatThrownBy(() -> second.list("intake/")).isInstanceOf(ObjectStorageUnavailableException.class)
                .hasMessageStartingWith("E-SGC-116")
                .satisfies(refused -> assertThat(((ObjectStorageUnavailableException) refused).reason())
                        .isEqualTo(ObjectStorage.BucketState.CLAIMED_BY_ANOTHER_INSTALLATION));
        assertThatThrownBy(() -> second.delete("intake/gw-1/1/1")).hasMessageStartingWith("E-SGC-116");
        assertThat(first.list("intake/")).containsExactly("intake/gw-1/1/1");

        final ClaimedObjectStorage beside = new ClaimedObjectStorage(storage, "bank-b/", installation(true));
        assertThat(beside.list("intake/")).isEmpty();
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void theRetentionRemovesNothingOnAPrefixAnotherInstallationClaimed(@TempDir final Path bucket) {
        final FileSystemObjectStorage storage = new FileSystemObjectStorage(bucket);
        new ClaimedObjectStorage(storage, "", installation(true)).create("intake/gw-9/1/1", new byte[] { 1 });
        final WriteLogInstallation other = installation(true);
        final WriteLogRetention retention = new WriteLogRetention(() -> new ClaimedObjectStorage(storage, "", other),
                () -> new Group(other, true, new AtomicLong()), new BufferedWriteLogPositions(), Duration.ZERO,
                Clock.systemUTC(), new SimpleMeterRegistry());

        assertThatThrownBy(retention::run).isInstanceOf(LeaderJobFailure.class).hasMessageContaining("E-SGC-116");
        assertThatThrownBy(retention::run).isInstanceOf(LeaderJobFailure.class);
        assertThat(storage.list("intake/")).containsExactly("intake/gw-9/1/1");
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void agreesOnTheFirstInstallationTheGroupCommittedAndKeepsItInItsSnapshot(@TempDir final Path bucket) {
        final WriteLogInstallation installation = installation(true);
        installation.apply(1, IntakeBatch.write(out -> IntakeBatch.writeText(out, "installation-1")));
        installation.apply(2, IntakeBatch.write(out -> IntakeBatch.writeText(out, "installation-2")));
        final FileSystemObjectStorage storage = new FileSystemObjectStorage(bucket);

        new ClaimedObjectStorage(storage, "", installation).list("intake/");

        assertThat(storage.read("installation")).hasValueSatisfying(
                bytes -> assertThat(new String(bytes, StandardCharsets.UTF_8)).isEqualTo("installation-1"));
        final WriteLogInstallation restored = installation(false);
        restored.restore(installation.snapshot());
        assertThat(restored.snapshot()).isEqualTo(installation.snapshot());
        assertThat(installation.kind()).isEqualTo(WriteLogInstallation.KIND);
        restored.restore(new byte[0]);
        assertThat(restored.snapshot()).isEmpty();
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void refusesWithARetryableErrorWhileTheGroupHasNotAgreedOnTheInstallation(@TempDir final Path bucket) {
        final FileSystemObjectStorage storage = new FileSystemObjectStorage(bucket);
        final ClaimedObjectStorage silent = new ClaimedObjectStorage(storage, "", installation(false));
        final ClaimedObjectStorage alone = new ClaimedObjectStorage(storage, "",
                new WriteLogInstallation(() -> null, WAIT));

        assertThatThrownBy(() -> silent.list("intake/")).hasMessageStartingWith("E-SGC-117");
        assertThatThrownBy(() -> alone.list("intake/")).hasMessageStartingWith("E-SGC-117");
        assertThat(storage.read("installation")).isEmpty();
    }
}

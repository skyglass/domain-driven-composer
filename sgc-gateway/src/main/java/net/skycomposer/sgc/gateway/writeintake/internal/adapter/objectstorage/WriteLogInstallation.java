package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.gateway.InstanceGroupEntries;
import net.skycomposer.sgc.gateway.InstanceGroupEntryApplier;
import net.skycomposer.sgc.storage.ObjectStorage;
import net.skycomposer.sgc.storage.ObjectStorage.BucketState;
import net.skycomposer.sgc.storage.ObjectStorage.CreateOutcome;
import net.skycomposer.sgc.storage.ObjectStorageUnavailableException;

/**
 * The installation that owns the write log's prefix in object storage (ADR-149): the instance group agrees on one
 * installation ID, the first proposal winning, and the prefix's object {@code installation} holds it, created with a
 * conditional create. A prefix whose object holds another ID belongs to another installation, so the write log neither
 * writes nor removes anything there.
 */
@SecondaryAdapter
final class WriteLogInstallation implements InstanceGroupEntryApplier {
    /** The kind of the instance group's entry that names the installation. */
    static final String KIND = "write-log-installation";
    /** The key of the object, under the prefix, that names the installation owning it. */
    static final String MARKER = "installation";

    private final Supplier<InstanceGroupEntries> group;
    private final Duration timeout;
    private final AtomicReference<CompletableFuture<String>> id = new AtomicReference<>(new CompletableFuture<>());
    private volatile boolean claimed;

    /**
     * @param group   the instance group, {@code null} without one
     * @param timeout how long an instance waits for the group to agree on the installation
     */
    WriteLogInstallation(final Supplier<InstanceGroupEntries> group, final Duration timeout) {
        this.group = Objects.requireNonNull(group, "group must not be null");
        this.timeout = Objects.requireNonNull(timeout, "timeout must not be null");
    }

    /**
     * Claims the prefix for this installation, once; a later call returns at once.
     *
     * @param storage   the object storage, without the prefix
     * @param markerKey the key of the prefix's object {@code installation}
     * @throws ObjectStorageUnavailableException when the prefix belongs to another installation, the group has not
     *                                           agreed on the installation yet, or the storage cannot be reached
     */
    // [impl -> dsn~buffered-asynchronous-writes~1]
    void claim(final ObjectStorage storage, final String markerKey) {
        if (this.claimed) {
            return;
        }
        final byte[] installation = agreed().getBytes(StandardCharsets.UTF_8);
        final boolean ours = storage.create(markerKey, installation) == CreateOutcome.CREATED
                || storage.read(markerKey).filter(stored -> Arrays.equals(stored, installation)).isPresent();
        if (!ours) {
            throw new ObjectStorageUnavailableException(BucketState.CLAIMED_BY_ANOTHER_INSTALLATION,
                    ErrorMessage.error("E-SGC-116")
                            .message("The write log's prefix {{key}} in object storage belongs to another installation "
                                    + "of the gateway.", markerKey)
                            .mitigation("Give every installation a prefix of its own with "
                                    + "sgc.gateway.object-storage.prefix, or a bucket of its own.")
                            .toString());
        }
        this.claimed = true;
    }

    private String agreed() {
        final CompletableFuture<String> installation = this.id.get();
        final InstanceGroupEntries entries = this.group.get();
        if (!installation.isDone() && entries != null) {
            // the first proposal the group commits names the installation; a later one changes nothing
            entries.propose(KIND, KIND, IntakeBatch.write(out -> IntakeBatch.writeText(out,
                    UUID.randomUUID().toString())));
        }
        try {
            return installation.get(entries == null ? 0 : this.timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (final InterruptedException _) {
            Thread.currentThread().interrupt();
            throw notAgreed();
        } catch (final ExecutionException | TimeoutException _) {
            throw notAgreed();
        }
    }

    private static ObjectStorageUnavailableException notAgreed() {
        return new ObjectStorageUnavailableException(BucketState.UNREACHABLE, ErrorMessage.error("E-SGC-117")
                .message("The instance group has not agreed on the installation of the write log yet.")
                .mitigation("Retry; if it keeps failing, check that the instance group has a leader.").toString());
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public void apply(final long index, final byte[] metadata) {
        // the first entry completes it; a later one changes nothing
        this.id.get().complete(IntakeBatch.read(metadata, IntakeBatch::readText));
    }

    @Override
    public byte[] snapshot() {
        final String installation = this.id.get().getNow(null);
        return installation == null ? new byte[0]
                : IntakeBatch.write(out -> IntakeBatch.writeText(out, installation));
    }

    @Override
    public void restore(final byte[] snapshot) {
        this.id.set(snapshot.length == 0 ? new CompletableFuture<>()
                : CompletableFuture.completedFuture(IntakeBatch.read(snapshot, IntakeBatch::readText)));
        this.claimed = false;
    }
}

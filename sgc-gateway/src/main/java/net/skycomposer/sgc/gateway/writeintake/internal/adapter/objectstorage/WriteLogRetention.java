package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import net.skycomposer.sgc.gateway.InstanceGroupEntries;
import net.skycomposer.sgc.gateway.InstanceGroupEntryApplier;
import net.skycomposer.sgc.gateway.LeaderJobFailure;
import net.skycomposer.sgc.gateway.LeaderJobFailureScope;
import net.skycomposer.sgc.storage.ObjectStorage;
import net.skycomposer.sgc.storage.ObjectStorageUnavailableException;

/**
 * Removes the write log's batch objects from object storage once nobody reads them any more (ADR-149): a batch whose
 * transactions are all applied, after {@code sgc.gateway.buffer.retention}, and an orphan upload that no commit
 * refers to, once the leader has seen it that long. Every peer then forgets a removed batch by the instance group's
 * entry.
 */
@SecondaryAdapter
final class WriteLogRetention implements InstanceGroupEntryApplier {
    private static final String INTAKE = "intake/";

    private final Supplier<ObjectStorage> storage;
    private final Supplier<InstanceGroupEntries> group;
    private final BufferedWriteLogPositions positions;
    private final Duration retention;
    private final Clock clock;
    private final Counter appliedRemoved;
    private final Counter orphansRemoved;
    private final Map<String, Instant> orphansSeen = new HashMap<>();

    /**
     * @param storage   the object storage, {@code null} without one
     * @param group     the instance group, {@code null} without one
     * @param positions the write log's state
     * @param retention how long a released batch or an orphan stays
     * @param clock     the leader's time
     * @param registry  where the removed objects are counted
     */
    @SuppressWarnings("java:S107")
    WriteLogRetention(final Supplier<ObjectStorage> storage, final Supplier<InstanceGroupEntries> group,
            final BufferedWriteLogPositions positions, final Duration retention, final Clock clock,
            final MeterRegistry registry) {
        this.storage = Objects.requireNonNull(storage, "storage must not be null");
        this.group = Objects.requireNonNull(group, "group must not be null");
        this.positions = Objects.requireNonNull(positions, "positions must not be null");
        this.retention = Objects.requireNonNull(retention, "retention must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.appliedRemoved = counter(registry, "applied");
        this.orphansRemoved = counter(registry, "orphan");
    }

    private static Counter counter(final MeterRegistry registry, final String kind) {
        return Counter.builder("sgc.buffer.retention.removed")
                .description("Batch objects of the write log the retention removed from object storage")
                .tag("kind", kind).register(registry);
    }

    /**
     * Removes what the retention allows, on the leader.
     *
     * @throws LeaderJobFailure with the scope {@code DEPENDENCY} when object storage cannot be reached
     */
    // [impl -> dsn~buffered-asynchronous-writes~1]
    synchronized void run() throws LeaderJobFailure {
        final ObjectStorage objects = this.storage.get();
        final InstanceGroupEntries entries = this.group.get();
        if (objects == null || entries == null) {
            return;
        }
        final Instant now = this.clock.instant();
        final Instant cutoff = now.minus(this.retention);
        try {
            for (final String objectKey : this.positions.releasedUpTo(cutoff.toEpochMilli())) {
                objects.delete(objectKey);
                this.appliedRemoved.increment();
                // a lost entry only removes the object again at the next run, which changes nothing
                entries.propose(BufferedWriteLogPositions.REMOVED_KIND, "removed/" + objectKey, entry(objectKey));
            }
            final Set<String> listed = new HashSet<>(objects.list(INTAKE));
            this.orphansSeen.keySet().retainAll(listed);
            for (final String objectKey : listed) {
                if (this.positions.known(objectKey)) {
                    this.orphansSeen.remove(objectKey);
                } else if (!this.orphansSeen.computeIfAbsent(objectKey, key -> now).isAfter(cutoff)) {
                    objects.delete(objectKey);
                    this.orphansSeen.remove(objectKey);
                    this.orphansRemoved.increment();
                }
            }
        } catch (final ObjectStorageUnavailableException unavailable) {
            throw new LeaderJobFailure(LeaderJobFailureScope.DEPENDENCY,
                    "The write log's retention cannot reach object storage: " + unavailable.getMessage(), unavailable);
        }
    }

    static byte[] entry(final String objectKey) {
        return IntakeBatch.write(out -> IntakeBatch.writeText(out, objectKey));
    }

    @Override
    public String kind() {
        return BufferedWriteLogPositions.REMOVED_KIND;
    }

    @Override
    public void apply(final long index, final byte[] metadata) {
        this.positions.removed(IntakeBatch.read(metadata, IntakeBatch::readText));
    }

    @Override
    public byte[] snapshot() {
        return new byte[0];
    }

    @Override
    public void restore(final byte[] snapshot) {
        // the write log's positions keep the released batches in their own snapshot
    }
}

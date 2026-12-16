package net.skycomposer.sgc.gateway.operations.internal.adapter.raft;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import net.skycomposer.sgc.gateway.InstanceGroupEntries;
import net.skycomposer.sgc.gateway.InstanceGroupEntryApplier;
import net.skycomposer.sgc.gateway.operations.application.port.EntryApplier;
import net.skycomposer.sgc.gateway.operations.domain.CommittedEntry;
import net.skycomposer.sgc.gateway.operations.domain.GroupEntry;

/**
 * The instance group's entries as the other modules propose and apply them (ADR-196), through the shared ports
 * {@link InstanceGroupEntries} and {@link InstanceGroupEntryApplier}.
 */
@SecondaryAdapter
public final class InstanceGroupSharedEntries implements InstanceGroupEntries {
    private final RatisInstanceGroup group;

    /** @param group the instance group */
    public InstanceGroupSharedEntries(final RatisInstanceGroup group) {
        this.group = Objects.requireNonNull(group, "group must not be null");
    }

    @Override
    public String instanceId() {
        return this.group.status().peer();
    }

    @Override
    public long term() {
        return this.group.status().term();
    }

    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    @Override
    public CompletableFuture<Long> propose(final String kind, final String idempotencyKey, final byte[] metadata) {
        try {
            return this.group.propose(new GroupEntry(kind, idempotencyKey, metadata)).thenApply(CommittedEntry::index);
        } catch (final IllegalArgumentException tooLarge) {
            return CompletableFuture.failedFuture(tooLarge);
        }
    }

    /**
     * @param applier a state another module keeps
     * @return the applier the group's state machine calls for it
     */
    public static EntryApplier applier(final InstanceGroupEntryApplier applier) {
        Objects.requireNonNull(applier, "applier must not be null");
        return new EntryApplier() {
            @Override
            public String kind() {
                return applier.kind();
            }

            @Override
            public void apply(final long index, final GroupEntry entry) {
                applier.apply(index, entry.metadata());
            }

            @Override
            public byte[] snapshot() {
                return applier.snapshot();
            }

            @Override
            public void restore(final byte[] snapshot) {
                applier.restore(snapshot);
            }
        };
    }
}

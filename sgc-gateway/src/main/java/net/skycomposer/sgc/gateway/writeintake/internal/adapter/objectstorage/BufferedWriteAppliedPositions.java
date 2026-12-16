package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import java.util.Objects;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import net.skycomposer.sgc.gateway.InstanceGroupEntryApplier;

/**
 * Applies the instance group's entries that record up to which position the applier committed a schema's log, so that
 * every peer knows each schema's backlog (ADR-149, ADR-52). The positions are part of the write log's state, whose
 * snapshot keeps them.
 */
@SecondaryAdapter
final class BufferedWriteAppliedPositions implements InstanceGroupEntryApplier {
    private final BufferedWriteLogPositions positions;

    BufferedWriteAppliedPositions(final BufferedWriteLogPositions positions) {
        this.positions = Objects.requireNonNull(positions, "positions must not be null");
    }

    /**
     * @param reference the schema's reference
     * @param schema    the schema
     * @param position  the applied position
     * @param time      the leader's time, in epoch milliseconds, which dates the batches it releases
     * @return the entry's metadata
     */
    static byte[] entry(final String reference, final String schema, final long position, final long time) {
        return IntakeBatch.write(out -> {
            IntakeBatch.writeText(out, reference);
            IntakeBatch.writeText(out, schema);
            out.writeLong(position);
            out.writeLong(time);
        });
    }

    @Override
    public String kind() {
        return BufferedWriteLogPositions.APPLIED_KIND;
    }

    @Override
    public void apply(final long index, final byte[] metadata) {
        IntakeBatch.read(metadata, in -> {
            final String reference = IntakeBatch.readText(in);
            final String schema = IntakeBatch.readText(in);
            final long position = in.readLong();
            // an entry written before it carried the time dates its batches at the last known time
            this.positions.applied(reference, schema, position, in.available() > 0 ? in.readLong() : 0);
            return index;
        });
    }

    @Override
    public byte[] snapshot() {
        return new byte[0];
    }

    @Override
    public void restore(final byte[] snapshot) {
        // the write log's positions restore the applied positions with their own snapshot
    }
}

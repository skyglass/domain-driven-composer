package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import net.skycomposer.sgc.database.spi.LogApplier;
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
     * @param outcomes  the outcomes of the transactions after the group's applied position
     * @return the entry's metadata
     */
    static byte[] entry(final String reference, final String schema, final long position, final long time,
            final List<LogApplier.TransactionOutcome> outcomes) {
        return IntakeBatch.write(out -> {
            IntakeBatch.writeText(out, reference);
            IntakeBatch.writeText(out, schema);
            out.writeLong(position);
            out.writeLong(time);
            out.writeInt(outcomes.size());
            for (final LogApplier.TransactionOutcome outcome : outcomes) {
                writeOutcome(out, outcome);
            }
        });
    }

    static void writeOutcome(final DataOutputStream out, final LogApplier.TransactionOutcome outcome)
            throws IOException {
        out.writeLong(outcome.position());
        IntakeBatch.writeText(out, outcome.transactionId());
        IntakeBatch.writeOptional(out, outcome.idempotencyKey().orElse(null));
        out.writeInt(outcome.rowCounts().size());
        for (final long count : outcome.rowCounts()) {
            out.writeLong(count);
        }
        IntakeBatch.writeOptional(out, outcome.sqlState().orElse(null));
    }

    static LogApplier.TransactionOutcome readOutcome(final DataInputStream in) throws IOException {
        final long position = in.readLong();
        final String transactionId = IntakeBatch.readText(in);
        final Optional<String> key = Optional.ofNullable(IntakeBatch.readOptional(in));
        final int statements = in.readInt();
        if (statements < 0 || statements > in.available() / Long.BYTES) {
            throw IntakeBatch.malformed(null);
        }
        final List<Long> rowCounts = new ArrayList<>(statements);
        for (int number = 0; number < statements; ++number) {
            rowCounts.add(in.readLong());
        }
        return new LogApplier.TransactionOutcome(position, transactionId, key, rowCounts,
                Optional.ofNullable(IntakeBatch.readOptional(in)));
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
            // an entry written before it carried the time dates its batches at the last known time, and one written
            // before it carried outcomes carries none
            final long time = in.available() > 0 ? in.readLong() : 0;
            final List<LogApplier.TransactionOutcome> outcomes = new ArrayList<>();
            final int count = in.available() > 0 ? in.readInt() : 0;
            for (int number = 0; number < count; ++number) {
                outcomes.add(readOutcome(in));
            }
            this.positions.applied(reference, schema, position, time, outcomes);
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

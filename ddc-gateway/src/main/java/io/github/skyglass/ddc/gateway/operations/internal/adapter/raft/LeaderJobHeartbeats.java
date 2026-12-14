package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.operations.application.port.EntryApplier;
import io.github.skyglass.ddc.gateway.operations.domain.GroupEntry;

/**
 * The committed heartbeats of the leader jobs (ADR-196): each job's last successful completion, keyed by its stable
 * kind, which every peer applies, keeps in its snapshot, and reads after a restart or a change of leader.
 */
@SecondaryAdapter
public final class LeaderJobHeartbeats implements EntryApplier {
    /** The kind of a heartbeat entry. */
    private static final String ENTRY_KIND = "leader-job-heartbeat";
    private final Map<String, Long> successes = new ConcurrentHashMap<>();

    @Override
    public String kind() {
        return ENTRY_KIND;
    }

    /**
     * @param job  the job's stable kind
     * @param time its successful completion
     * @return the entry that records it
     */
    static GroupEntry entry(final String job, final Instant time) {
        final long micros = TimeUnit.SECONDS.toMicros(time.getEpochSecond()) + time.getNano() / 1_000;
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeUTF(job);
            out.writeLong(micros);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return new GroupEntry(ENTRY_KIND, ENTRY_KIND + ":" + job + ":" + micros, bytes.toByteArray());
    }

    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    @Override
    public void apply(final long index, final GroupEntry entry) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(entry.metadata()))) {
            this.successes.merge(in.readUTF(), in.readLong(), Math::max);
        } catch (final IOException exception) {
            throw invalid(exception);
        }
    }

    /**
     * @param job the job's stable kind
     * @return its latest committed success, if it has one
     */
    public Optional<Instant> lastSuccess(final String job) {
        return Optional.ofNullable(this.successes.get(job))
                .map(micros -> Instant.EPOCH.plus(micros, java.time.temporal.ChronoUnit.MICROS));
    }

    @Override
    public byte[] snapshot() {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            final Map<String, Long> copy = Map.copyOf(this.successes);
            out.writeInt(copy.size());
            for (final Map.Entry<String, Long> success : copy.entrySet()) {
                out.writeUTF(success.getKey());
                out.writeLong(success.getValue());
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return bytes.toByteArray();
    }

    @Override
    public void restore(final byte[] snapshot) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(snapshot))) {
            this.successes.clear();
            final int count = in.readInt();
            for (int number = 0; number < count; ++number) {
                this.successes.put(in.readUTF(), in.readLong());
            }
            if (in.available() > 0) {
                throw invalid(null);
            }
        } catch (final IOException exception) {
            throw invalid(exception);
        }
    }

    private static IllegalStateException invalid(final IOException cause) {
        return new IllegalStateException(ErrorMessage.error("E-DDC-72")
                .message("A leader job heartbeat of the instance group is truncated or has trailing data.")
                .mitigation("Restore the peer's storage, or let it rejoin the group as a listener with empty storage.")
                .toString(), cause);
    }
}

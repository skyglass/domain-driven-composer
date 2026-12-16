package net.skycomposer.sgc.gateway.logapply.internal.adapter.instancegroup;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import net.skycomposer.sgc.gateway.DeadLetterNotices;
import net.skycomposer.sgc.gateway.InstanceGroupEntries;
import net.skycomposer.sgc.gateway.InstanceGroupEntryApplier;
import net.skycomposer.sgc.gateway.logapply.application.port.DeadLetterAnnouncements;
import net.skycomposer.sgc.gateway.logapply.domain.BufferedDeadLetter;

/**
 * The dead letters of the apply as the instance group commits them (ADR-149, ADR-52): the leader proposes each one, and
 * every peer keeps the newest until the session that wrote it takes its warning {@code W-SGC-97}.
 */
@SecondaryAdapter
public final class InstanceGroupDeadLetters implements DeadLetterAnnouncements, DeadLetterNotices,
        InstanceGroupEntryApplier {
    /** The kind of a dead letter's entry in the instance group. */
    static final String KIND = "buffered-write-dead-letter";
    /** How many dead letters every peer keeps for their sessions at most. */
    static final int MAX_KEPT = 10_000;
    private static final System.Logger LOG = System.getLogger(InstanceGroupDeadLetters.class.getName());

    private final Supplier<InstanceGroupEntries> group;
    private final Map<String, BufferedDeadLetter> kept = new LinkedHashMap<>();

    /** @param group the instance group, asked for when a dead letter is announced; {@code null} without one */
    public InstanceGroupDeadLetters(final Supplier<InstanceGroupEntries> group) {
        this.group = Objects.requireNonNull(group, "group must not be null");
    }

    @Override
    public void announce(final BufferedDeadLetter deadLetter) {
        final InstanceGroupEntries entries = this.group.get();
        if (entries == null) {
            apply(0, entry(deadLetter));
            return;
        }
        entries.propose(KIND, "dead-letter/" + deadLetter.transactionId(), entry(deadLetter)).exceptionally(failure -> {
            LOG.log(System.Logger.Level.WARNING, "{0} The session that wrote it gets no notice: {1}",
                    deadLetter.warning(), failure.getMessage());
            return 0L;
        });
    }

    @Override
    public synchronized List<Notice> take(final Collection<String> transactionIds) {
        final List<Notice> notices = new ArrayList<>();
        for (final String transactionId : transactionIds) {
            final BufferedDeadLetter deadLetter = this.kept.remove(transactionId);
            if (deadLetter != null) {
                notices.add(new Notice(transactionId, deadLetter.warning()));
            }
        }
        return notices;
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public void apply(final long index, final byte[] metadata) {
        final BufferedDeadLetter deadLetter = read(metadata, in -> List.of(readOne(in))).getFirst();
        synchronized (this) {
            this.kept.put(deadLetter.transactionId(), deadLetter);
            if (this.kept.size() > MAX_KEPT) {
                this.kept.remove(this.kept.keySet().iterator().next());
            }
        }
    }

    @Override
    public synchronized byte[] snapshot() {
        final List<BufferedDeadLetter> all = List.copyOf(this.kept.values());
        return write(out -> {
            out.writeInt(all.size());
            for (final BufferedDeadLetter deadLetter : all) {
                writeOne(out, deadLetter);
            }
        });
    }

    @Override
    public synchronized void restore(final byte[] snapshot) {
        this.kept.clear();
        if (snapshot.length == 0) {
            return;
        }
        read(snapshot, in -> {
            final int count = in.readInt();
            final List<BufferedDeadLetter> all = new ArrayList<>(count);
            for (int number = 0; number < count; ++number) {
                all.add(readOne(in));
            }
            return all;
        }).forEach(deadLetter -> this.kept.put(deadLetter.transactionId(), deadLetter));
    }

    static byte[] entry(final BufferedDeadLetter deadLetter) {
        return write(out -> writeOne(out, deadLetter));
    }

    private static void writeOne(final DataOutputStream out, final BufferedDeadLetter deadLetter) throws IOException {
        out.writeUTF(deadLetter.reference());
        out.writeUTF(deadLetter.schema());
        out.writeLong(deadLetter.position());
        out.writeUTF(deadLetter.transactionId());
        out.writeUTF(deadLetter.sqlState());
    }

    private static BufferedDeadLetter readOne(final DataInputStream in) throws IOException {
        return new BufferedDeadLetter(in.readUTF(), in.readUTF(), in.readLong(), in.readUTF(), in.readUTF());
    }

    @FunctionalInterface
    private interface Writing {
        void to(DataOutputStream out) throws IOException;
    }

    @FunctionalInterface
    private interface Reading {
        List<BufferedDeadLetter> from(DataInputStream in) throws IOException;
    }

    private static byte[] write(final Writing writing) {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            writing.to(out);
        } catch (final IOException failure) {
            throw new UncheckedIOException(failure);
        }
        return bytes.toByteArray();
    }

    private static List<BufferedDeadLetter> read(final byte[] bytes, final Reading reading) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            return reading.from(in);
        } catch (final IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}

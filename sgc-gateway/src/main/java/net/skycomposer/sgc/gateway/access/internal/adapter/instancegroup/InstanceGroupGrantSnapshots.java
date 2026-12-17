package net.skycomposer.sgc.gateway.access.internal.adapter.instancegroup;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import net.skycomposer.sgc.database.spi.SchemaGrants;
import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.gateway.InstanceGroupEntries;
import net.skycomposer.sgc.gateway.InstanceGroupEntryApplier;
import net.skycomposer.sgc.gateway.access.application.port.GrantSnapshots;
import net.skycomposer.sgc.gateway.access.domain.GrantSnapshot;

/**
 * The grant snapshots as the instance group commits them (ADR-146, ADR-52): a {@code grant-snapshot} entry holds one
 * schema's grants and when they were read, and a {@code grant-snapshot-refreshed} entry the time of a refresh of a
 * reference and the schemas it read. Every peer applies both kinds, so each instance decides from the same snapshots.
 */
@SecondaryAdapter
public final class InstanceGroupGrantSnapshots implements GrantSnapshots, InstanceGroupEntryApplier {
    /** The kind of a schema's grants. */
    static final String KIND = "grant-snapshot";
    /** The kind of a refresh of a reference. */
    static final String REFRESHED_KIND = "grant-snapshot-refreshed";
    private static final System.Logger LOG = System.getLogger(InstanceGroupGrantSnapshots.class.getName());

    private final Supplier<InstanceGroupEntries> group;
    private final Map<Key, Recorded> recorded = new HashMap<>();
    private final Map<String, Refresh> refreshes = new HashMap<>();

    /** The schema of a reference. */
    private record Key(String reference, String schema) {
    }

    /** A schema's grants and when they were read. */
    private record Recorded(SchemaGrants grants, Instant read) {
    }

    /** A reference's last refresh and the schemas it read. */
    private record Refresh(Instant at, Set<String> schemas) {
    }

    /** @param group the instance group, asked for at each proposal; {@code null} without one */
    public InstanceGroupGrantSnapshots(final Supplier<InstanceGroupEntries> group) {
        this.group = Objects.requireNonNull(group, "group must not be null");
    }

    @Override
    public synchronized Optional<GrantSnapshot> snapshot(final String reference, final String schema) {
        final Recorded found = this.recorded.get(new Key(reference, schema));
        if (found == null) {
            return Optional.empty();
        }
        final Refresh refresh = this.refreshes.get(reference);
        final Instant refreshed = refresh != null && refresh.schemas().contains(schema)
                && refresh.at().isAfter(found.read()) ? refresh.at() : found.read();
        return Optional.of(new GrantSnapshot(found.grants(), refreshed));
    }

    @Override
    public void recordGrants(final String reference, final SchemaGrants grants, final Instant read) {
        propose(KIND, "grant-snapshot/" + reference + "/" + grants.schema() + "/" + read.toEpochMilli(),
                write(out -> writeGrants(out, reference, grants, read)), this::apply);
    }

    @Override
    public void refreshed(final String reference, final Set<String> schemas, final Instant refreshed) {
        propose(REFRESHED_KIND, "grant-snapshot-refreshed/" + reference + "/" + refreshed.toEpochMilli(),
                write(out -> writeRefresh(out, reference, schemas, refreshed)), this::applyRefresh);
    }

    private void propose(final String kind, final String key, final byte[] entry, final Applying local) {
        final InstanceGroupEntries entries = this.group.get();
        if (entries == null) {
            local.apply(0, entry);
            return;
        }
        entries.propose(kind, key, entry).exceptionally(failure -> {
            LOG.log(System.Logger.Level.WARNING, () -> ErrorMessage.warning("W-SGC-130")
                    .message("The grant snapshot entry {{key}} was not committed: {{cause}}.", key,
                            String.valueOf(failure.getMessage()))
                    .mitigation("Check the instance group's health; the next refresh proposes the grants again.")
                    .toString());
            return 0L;
        });
    }

    @FunctionalInterface
    private interface Applying {
        void apply(long index, byte[] entry);
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public void apply(final long index, final byte[] metadata) {
        read(metadata, in -> {
            readGrants(in);
            return null;
        });
    }

    /**
     * @param index    the entry's index
     * @param metadata a {@code grant-snapshot-refreshed} entry
     */
    void applyRefresh(final long index, final byte[] metadata) {
        read(metadata, in -> {
            readRefresh(in);
            return null;
        });
    }

    @Override
    public synchronized byte[] snapshot() {
        final Map<Key, Recorded> all = new LinkedHashMap<>(this.recorded);
        return write(out -> {
            out.writeInt(all.size());
            for (final Map.Entry<Key, Recorded> entry : all.entrySet()) {
                writeGrants(out, entry.getKey().reference(), entry.getValue().grants(), entry.getValue().read());
            }
        });
    }

    @Override
    public synchronized void restore(final byte[] snapshot) {
        this.recorded.clear();
        if (snapshot.length == 0) {
            return;
        }
        read(snapshot, in -> {
            final int count = in.readInt();
            for (int number = 0; number < count; ++number) {
                readGrants(in);
            }
            return null;
        });
    }

    /** @return the applier of the refreshes, which the instance group calls for their entries */
    public InstanceGroupEntryApplier refreshes() {
        return new InstanceGroupEntryApplier() {
            @Override
            public String kind() {
                return REFRESHED_KIND;
            }

            @Override
            public void apply(final long index, final byte[] metadata) {
                applyRefresh(index, metadata);
            }

            @Override
            public byte[] snapshot() {
                synchronized (InstanceGroupGrantSnapshots.this) {
                    final Map<String, Refresh> all = new TreeMap<>(InstanceGroupGrantSnapshots.this.refreshes);
                    return write(out -> {
                        out.writeInt(all.size());
                        for (final Map.Entry<String, Refresh> entry : all.entrySet()) {
                            writeRefresh(out, entry.getKey(), entry.getValue().schemas(), entry.getValue().at());
                        }
                    });
                }
            }

            @Override
            public void restore(final byte[] snapshot) {
                synchronized (InstanceGroupGrantSnapshots.this) {
                    InstanceGroupGrantSnapshots.this.refreshes.clear();
                    if (snapshot.length == 0) {
                        return;
                    }
                    read(snapshot, in -> {
                        final int count = in.readInt();
                        for (int number = 0; number < count; ++number) {
                            readRefresh(in);
                        }
                        return null;
                    });
                }
            }
        };
    }

    private synchronized void readGrants(final DataInputStream in) throws IOException {
        final String reference = in.readUTF();
        final Instant read = Instant.ofEpochMilli(in.readLong());
        final String schema = in.readUTF();
        final int tableCount = in.readInt();
        final List<SchemaGrants.Table> tables = new ArrayList<>(tableCount);
        for (int table = 0; table < tableCount; ++table) {
            final String name = in.readUTF();
            final List<String> columns = strings(in);
            final boolean rowSecurity = in.readBoolean();
            final Map<String, String> sequences = new HashMap<>();
            final int sequenceCount = in.readInt();
            for (int sequence = 0; sequence < sequenceCount; ++sequence) {
                sequences.put(in.readUTF(), in.readUTF());
            }
            tables.add(new SchemaGrants.Table(name, columns, rowSecurity, sequences));
        }
        final int roleCount = in.readInt();
        final Map<String, SchemaGrants.RoleGrants> roles = new HashMap<>();
        for (int role = 0; role < roleCount; ++role) {
            final String name = in.readUTF();
            final int privilegeCount = in.readInt();
            final Map<String, SchemaGrants.TablePrivileges> privileges = new HashMap<>();
            for (int table = 0; table < privilegeCount; ++table) {
                privileges.put(in.readUTF(), new SchemaGrants.TablePrivileges(new HashSet<>(strings(in)),
                        new HashSet<>(strings(in)), new HashSet<>(strings(in)), in.readBoolean(), in.readBoolean()));
            }
            roles.put(name, new SchemaGrants.RoleGrants(privileges, new HashSet<>(strings(in))));
        }
        final Key key = new Key(reference, schema);
        final Recorded known = this.recorded.get(key);
        if (known == null || !known.read().isAfter(read)) {
            this.recorded.put(key, new Recorded(new SchemaGrants(schema, tables, roles), read));
        }
    }

    private synchronized void readRefresh(final DataInputStream in) throws IOException {
        final String reference = in.readUTF();
        final Instant at = Instant.ofEpochMilli(in.readLong());
        final Set<String> schemas = Set.copyOf(strings(in));
        final Refresh known = this.refreshes.get(reference);
        if (known == null || !known.at().isAfter(at)) {
            this.refreshes.put(reference, new Refresh(at, schemas));
        }
    }

    private static void writeGrants(final DataOutputStream out, final String reference, final SchemaGrants grants,
            final Instant read) throws IOException {
        out.writeUTF(reference);
        out.writeLong(read.toEpochMilli());
        out.writeUTF(grants.schema());
        out.writeInt(grants.tables().size());
        for (final SchemaGrants.Table table : grants.tables()) {
            out.writeUTF(table.name());
            strings(out, table.columns());
            out.writeBoolean(table.rowSecurity());
            final Map<String, String> sequences = new TreeMap<>(table.defaultSequences());
            out.writeInt(sequences.size());
            for (final Map.Entry<String, String> sequence : sequences.entrySet()) {
                out.writeUTF(sequence.getKey());
                out.writeUTF(sequence.getValue());
            }
        }
        final Map<String, SchemaGrants.RoleGrants> roles = new TreeMap<>(grants.roles());
        out.writeInt(roles.size());
        for (final Map.Entry<String, SchemaGrants.RoleGrants> role : roles.entrySet()) {
            out.writeUTF(role.getKey());
            final Map<String, SchemaGrants.TablePrivileges> tables = new TreeMap<>(role.getValue().tables());
            out.writeInt(tables.size());
            for (final Map.Entry<String, SchemaGrants.TablePrivileges> table : tables.entrySet()) {
                out.writeUTF(table.getKey());
                strings(out, new TreeSet<>(table.getValue().select()));
                strings(out, new TreeSet<>(table.getValue().insert()));
                strings(out, new TreeSet<>(table.getValue().update()));
                out.writeBoolean(table.getValue().delete());
                out.writeBoolean(table.getValue().bypassRowSecurity());
            }
            strings(out, new TreeSet<>(role.getValue().sequences()));
        }
    }

    private static void writeRefresh(final DataOutputStream out, final String reference, final Set<String> schemas,
            final Instant at) throws IOException {
        out.writeUTF(reference);
        out.writeLong(at.toEpochMilli());
        strings(out, new TreeSet<>(schemas));
    }

    private static void strings(final DataOutputStream out, final java.util.Collection<String> values)
            throws IOException {
        out.writeInt(values.size());
        for (final String value : values) {
            out.writeUTF(value);
        }
    }

    private static List<String> strings(final DataInputStream in) throws IOException {
        final int count = in.readInt();
        final List<String> values = new ArrayList<>(count);
        for (int number = 0; number < count; ++number) {
            values.add(in.readUTF());
        }
        return values;
    }

    @FunctionalInterface
    private interface Writing {
        void to(DataOutputStream out) throws IOException;
    }

    @FunctionalInterface
    private interface Reading {
        Void from(DataInputStream in) throws IOException;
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

    private static void read(final byte[] bytes, final Reading reading) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            reading.from(in);
        } catch (final IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}

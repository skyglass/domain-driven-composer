package io.github.skyglass.ddc.gateway.operations;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.skyglass.ddc.gateway.operations.application.port.EntryApplier;
import io.github.skyglass.ddc.gateway.operations.domain.GroupEntry;
import io.github.skyglass.ddc.gateway.operations.internal.adapter.raft.InstanceGroupPeers;
import io.github.skyglass.ddc.storage.ObjectStorage;
import io.github.skyglass.ddc.storage.ObjectStorage.CreateOutcome;
import io.github.skyglass.ddc.storage.S3ObjectStorage;
import io.github.skyglass.ddc.storage.S3StorageSettings;
import io.github.skyglass.ddc.testsupport.SeaweedFsFixture;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;

/**
 * Probes the proprietary format of the transaction log on SeaweedFS before any code depends on it
 * (doc/experiments/transaction-logs.md): an instance uploads a mixed batch of several logs under {@code intake/}, the
 * instance group commits its metadata and gives its entries their positions, and compaction rewrites committed batches
 * into per-log objects under {@code logs/}, keyed by their first position, with a chained checksum (ADR-156, ADR-196).
 * Its report, with the machine's load average at the start and the end, goes to
 * {@code target/transaction-log-probe/results.md}.
 */
@Tag("Slow")
class TransactionLogProbeIT {
    private static final String KIND = "intake-batch";
    private static final int ENTRY_BYTES = 200;
    private static final int REPEATS = 20;
    private static final Duration WAIT = Duration.ofSeconds(20);
    private static final Path OUTPUT = Path.of("target", "transaction-log-probe");
    private static final StringBuilder REPORT = new StringBuilder();
    private static ObjectStorage storage;

    @BeforeAll
    static void connect() {
        storage = new S3ObjectStorage(new S3StorageSettings(SeaweedFsFixture.endpoint(),
                SeaweedFsFixture.createBucket("transaction-log-probe"), SeaweedFsFixture.REGION,
                () -> SeaweedFsFixture.ACCESS_KEY_ID, () -> SeaweedFsFixture.SECRET_ACCESS_KEY, Duration.ofSeconds(5),
                Duration.ofSeconds(30)));
        REPORT.append("# Transaction log probe on SeaweedFS\n\n").append(loadAverage("start"));
    }

    @AfterAll
    static void report() throws IOException {
        REPORT.append('\n').append(loadAverage("end"));
        Files.createDirectories(OUTPUT);
        Files.writeString(OUTPUT.resolve("results.md"), REPORT);
    }

    // [itest -> dsn~transaction-log-in-object-storage~1]
    @Test
    void measuresTheLatencyOfABatchUploadedAndCommittedOnOneAndOnThreePeers(@TempDir final Path directory) {
        REPORT.append("""

                ## A batch: upload under intake/, commit its metadata in the instance group

                | Peers | Entries | Bytes | p50 ms | p99 ms | max ms |
                |---|---|---|---|---|---|
                """);
        try (InstanceGroupPeers alone = InstanceGroupPeers.alone(directory.resolve("alone"))
                .with(PositionApplier::new)) {
            alone.startAll();
            final String leader = alone.awaitLeader(WAIT).orElseThrow();
            measure("1", alone, leader);
        }
        try (InstanceGroupPeers three = InstanceGroupPeers.of(directory.resolve("three"), 3,
                TestCertificateAuthority.instances()).with(PositionApplier::new)) {
            three.startAll();
            final String leader = three.awaitLeader(WAIT).orElseThrow();
            final String follower = three.ids().stream().filter(id -> !id.equals(leader)).findFirst().orElseThrow();
            measure("3, from a follower", three, follower);
        }
    }

    // [itest -> dsn~transaction-log-in-object-storage~1]
    @Test
    void compactsMixedIntakeBatchesIntoPerLogObjectsEveryEntryOnceAndInOrder(@TempDir final Path directory) {
        try (InstanceGroupPeers peers = InstanceGroupPeers.of(directory, 3, TestCertificateAuthority.instances())
                .with(PositionApplier::new)) {
            peers.startAll();
            peers.awaitLeader(WAIT).orElseThrow();
            final Map<String, List<String>> written = new LinkedHashMap<>();
            int sequence = 0;
            for (final String instance : peers.ids()) {
                for (int batch = 0; batch < 4; ++batch) {
                    final List<Entry> entries = new ArrayList<>();
                    for (int number = 0; number < 5; ++number) {
                        final String log = "log-" + (number % 3);
                        final String payload = instance + "/" + batch + "/" + number;
                        entries.add(new Entry(log, payload.getBytes(StandardCharsets.UTF_8)));
                        written.computeIfAbsent(log, ignored -> new ArrayList<>()).add(payload);
                    }
                    upload(peers, instance, "intake/" + instance + "/1/" + ++sequence, entries).join();
                }
            }
            final PositionApplier positions = awaitApplied(peers, sequence);
            final long started = System.nanoTime();
            final int objects = compact(positions.committed(), "compactor-a");
            final double millis = (System.nanoTime() - started) / 1e6;
            for (final Map.Entry<String, List<String>> log : written.entrySet()) {
                final List<String> read = readLog(log.getKey());
                assertThat(read).as("log %s", log.getKey()).containsExactlyInAnyOrderElementsOf(log.getValue());
                assertThat(read).doesNotHaveDuplicates();
            }
            REPORT.append(String.format(Locale.ROOT, """

                    ## Compaction of mixed batches

                    %d intake batches of 5 entries across 3 logs, written by three instances, compacted into %d
                    per-log objects in %.0f ms; every entry once, in position order, with an unbroken checksum chain.
                    """, sequence, objects, millis));
        }
    }

    // [itest -> dsn~transaction-log-in-object-storage~1]
    @Test
    void ofTwoCompactorsRacingForOnePositionExactlyOneWinsAndNothingIsOverwritten(@TempDir final Path directory)
            throws InterruptedException {
        try (InstanceGroupPeers peers = InstanceGroupPeers.alone(directory).with(PositionApplier::new)) {
            peers.startAll();
            final String leader = peers.awaitLeader(WAIT).orElseThrow();
            final int rounds = 20;
            for (int round = 1; round <= rounds; ++round) {
                upload(peers, leader, "intake/race/1/" + round,
                        List.of(new Entry("race-log", ("entry " + round).getBytes(StandardCharsets.UTF_8)))).join();
            }
            final List<Committed> committed = awaitApplied(peers, rounds).committed();
            final List<CreateOutcome> a = new CopyOnWriteArrayList<>();
            final List<CreateOutcome> b = new CopyOnWriteArrayList<>();
            final CountDownLatch start = new CountDownLatch(1);
            final Thread first = Thread.ofVirtual().start(() -> race(start, committed, "compactor-a", a));
            final Thread second = Thread.ofVirtual().start(() -> race(start, committed, "compactor-b", b));
            start.countDown();
            first.join();
            second.join();
            int wonByA = 0;
            for (int index = 0; index < committed.size(); ++index) {
                assertThat(List.of(a.get(index), b.get(index))).containsExactlyInAnyOrder(CreateOutcome.CREATED,
                        CreateOutcome.LOST_RACE);
                final Committed one = committed.get(index);
                final String winner = a.get(index) == CreateOutcome.CREATED ? "compactor-a" : "compactor-b";
                wonByA += winner.equals("compactor-a") ? 1 : 0;
                final byte[] stored = storage.read(logKey("race-log", one.first().get("race-log"))).orElseThrow();
                assertThat(LogObject.decode(stored).compactor()).isEqualTo(winner);
            }
            REPORT.append(String.format(Locale.ROOT, """

                    ## Two compactors racing for one position

                    %d positions, each claimed by two compactors at once: exactly one created each object (%d by A, %d
                    by B), the other learnt that it lost, and every stored object holds its winner's bytes.
                    """, rounds, wonByA, rounds - wonByA));
        }
    }

    private static void measure(final String label, final InstanceGroupPeers peers, final String writer) {
        int sequence = 0;
        for (final int size : new int[] { 1, 10, 100, 1000 }) {
            final List<Double> millis = new ArrayList<>();
            int bytes = 0;
            for (int repeat = 0; repeat < REPEATS + 3; ++repeat) {
                final List<Entry> entries = new ArrayList<>();
                for (int number = 0; number < size; ++number) {
                    final byte[] payload = new byte[ENTRY_BYTES];
                    Arrays.fill(payload, (byte) number);
                    entries.add(new Entry("log-" + (number % 4), payload));
                }
                final String key = "intake/" + writer + "-" + label.charAt(0) + "/1/" + ++sequence;
                final long started = System.nanoTime();
                bytes = upload(peers, writer, key, entries).join();
                if (repeat >= 3) {
                    millis.add((System.nanoTime() - started) / 1e6);
                }
            }
            millis.sort(null);
            REPORT.append(String.format(Locale.ROOT, "| %s | %d | %d | %.1f | %.1f | %.1f |%n", label, size, bytes,
                    millis.get(millis.size() / 2), millis.get((int) Math.ceil(millis.size() * 0.99) - 1),
                    millis.get(millis.size() - 1)));
        }
    }

    /** Uploads a mixed batch under {@code intake/} and commits its metadata; completes with the batch's size. */
    private static CompletableFuture<Integer> upload(final InstanceGroupPeers peers, final String instance,
            final String key, final List<Entry> entries) {
        final byte[] batch = IntakeBatch.encode(entries);
        assertThat(storage.create(key, batch)).isEqualTo(CreateOutcome.CREATED);
        final Map<String, Integer> counts = new LinkedHashMap<>();
        entries.forEach(entry -> counts.merge(entry.log(), 1, Integer::sum));
        final byte[] metadata = Metadata.encode(key, counts);
        assertThat(metadata.length).isLessThan(GroupEntry.MAX_METADATA_BYTES);
        return peers.propose(instance, KIND, key, metadata).thenApply(committed -> batch.length);
    }

    private static PositionApplier awaitApplied(final InstanceGroupPeers peers, final int batches) {
        final String any = peers.ids().getFirst();
        final PositionApplier positions = (PositionApplier) peers.applier(any);
        assertThat(InstanceGroupPeers.await(() -> positions.committed().size() >= batches, WAIT)).isTrue();
        return positions;
    }

    /** Rewrites committed intake batches into per-log objects; returns how many objects it created. */
    private static int compact(final List<Committed> committed, final String compactor) {
        final Map<String, byte[]> chains = new HashMap<>();
        int created = 0;
        for (final Committed one : committed) {
            final List<Entry> entries = IntakeBatch.decode(storage.read(one.key()).orElseThrow());
            final Map<String, List<byte[]>> byLog = new LinkedHashMap<>();
            entries.forEach(entry -> byLog.computeIfAbsent(entry.log(), ignored -> new ArrayList<>())
                    .add(entry.payload()));
            for (final Map.Entry<String, List<byte[]>> log : byLog.entrySet()) {
                final long first = one.first().get(log.getKey());
                final byte[] previous = chains.getOrDefault(log.getKey(), new byte[32]);
                final LogObject object = LogObject.of(compactor, first, log.getValue(), previous);
                chains.put(log.getKey(), object.last());
                if (storage.create(logKey(log.getKey(), first), object.encode()) == CreateOutcome.CREATED) {
                    ++created;
                }
            }
        }
        return created;
    }

    private static void race(final CountDownLatch start, final List<Committed> committed, final String compactor,
            final List<CreateOutcome> outcomes) {
        try {
            start.await();
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            return;
        }
        for (final Committed one : committed) {
            final List<Entry> entries = IntakeBatch.decode(storage.read(one.key()).orElseThrow());
            final long first = one.first().get("race-log");
            final LogObject object = LogObject.of(compactor, first, entries.stream().map(Entry::payload).toList(),
                    new byte[32]);
            outcomes.add(storage.create(logKey("race-log", first), object.encode()));
        }
    }

    /** Reads every object of a log in position order and checks its positions and checksum chain. */
    private static List<String> readLog(final String log) {
        final List<String> payloads = new ArrayList<>();
        byte[] previous = new byte[32];
        long next = 1;
        for (final String key : storage.list("logs/" + log + "/")) {
            final LogObject object = LogObject.decode(storage.read(key).orElseThrow());
            assertThat(object.first()).as("first position of %s", key).isEqualTo(next);
            assertThat(LogObject.of(object.compactor(), object.first(), object.payloads(), previous).last())
                    .as("checksum chain at %s", key).isEqualTo(object.last());
            previous = object.last();
            next += object.payloads().size();
            object.payloads().forEach(payload -> payloads.add(new String(payload, StandardCharsets.UTF_8)));
        }
        return payloads;
    }

    /** Positions are zero-padded, so that listing the keys gives the position order. */
    private static String logKey(final String log, final long first) {
        return String.format(Locale.ROOT, "logs/%s/%019d", log, first);
    }

    private static String loadAverage(final String when) {
        return String.format(Locale.ROOT, "Load average at the %s: %.2f on %d processors.%n", when,
                ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage(),
                Runtime.getRuntime().availableProcessors());
    }

    private record Entry(String log, byte[] payload) {
    }

    /** A committed intake batch: its object key and the first position of each of its logs. */
    private record Committed(String key, Map<String, Long> first) {
    }

    /** A mixed batch of entries of several logs, as an instance uploads it under {@code intake/}. */
    private static final class IntakeBatch {
        static byte[] encode(final List<Entry> entries) {
            final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(bytes)) {
                out.writeByte(1);
                out.writeInt(entries.size());
                for (final Entry entry : entries) {
                    out.writeUTF(entry.log());
                    out.writeInt(entry.payload().length);
                    out.write(entry.payload());
                }
            } catch (final IOException exception) {
                throw new UncheckedIOException(exception);
            }
            return bytes.toByteArray();
        }

        static List<Entry> decode(final byte[] bytes) {
            try (DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(bytes))) {
                assertThat(in.readByte()).isEqualTo((byte) 1);
                final int count = in.readInt();
                final List<Entry> entries = new ArrayList<>(count);
                for (int index = 0; index < count; ++index) {
                    entries.add(new Entry(in.readUTF(), in.readNBytes(in.readInt())));
                }
                return entries;
            } catch (final IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
    }

    /** The metadata of an intake batch in the instance group: its key and how many entries each log has in it. */
    private static final class Metadata {
        static byte[] encode(final String key, final Map<String, Integer> counts) {
            final StringBuilder text = new StringBuilder(key);
            counts.forEach((log, count) -> text.append('\n').append(log).append('=').append(count));
            return text.toString().getBytes(StandardCharsets.UTF_8);
        }

        static Map.Entry<String, Map<String, Integer>> decode(final byte[] bytes) {
            final String[] lines = new String(bytes, StandardCharsets.UTF_8).split("\n");
            final Map<String, Integer> counts = new LinkedHashMap<>();
            for (int index = 1; index < lines.length; ++index) {
                final int equals = lines[index].indexOf('=');
                counts.put(lines[index].substring(0, equals), Integer.parseInt(lines[index].substring(equals + 1)));
            }
            return Map.entry(lines[0], counts);
        }
    }

    /** Gives each committed batch's entries their positions, per log, in commit order. */
    private static final class PositionApplier implements EntryApplier {
        private final Map<String, Long> next = new HashMap<>();
        private final List<Committed> committed = new ArrayList<>();

        @Override
        public String kind() {
            return KIND;
        }

        @Override
        public synchronized void apply(final long index, final GroupEntry entry) {
            final Map.Entry<String, Map<String, Integer>> metadata = Metadata.decode(entry.metadata());
            final Map<String, Long> first = new LinkedHashMap<>();
            metadata.getValue().forEach((log, count) -> {
                final long position = this.next.getOrDefault(log, 1L);
                first.put(log, position);
                this.next.put(log, position + count);
            });
            this.committed.add(new Committed(metadata.getKey(), first));
        }

        @Override
        public synchronized byte[] snapshot() {
            return new byte[0];
        }

        @Override
        public synchronized void restore(final byte[] snapshot) {
            // The probe never restarts a peer.
        }

        synchronized List<Committed> committed() {
            return List.copyOf(this.committed);
        }
    }

    /**
     * A per-log object under {@code logs/}: its compactor, its first position, its entries, and the checksum chained
     * over the previous object's last checksum and every entry with its position.
     */
    private record LogObject(String compactor, long first, List<byte[]> payloads, byte[] last) {
        static LogObject of(final String compactor, final long first, final List<byte[]> payloads,
                final byte[] previous) {
            try {
                byte[] chain = previous;
                long position = first;
                for (final byte[] payload : payloads) {
                    final MessageDigest digest = MessageDigest.getInstance("SHA-256");
                    digest.update(chain);
                    digest.update(Long.toString(position++).getBytes(StandardCharsets.UTF_8));
                    digest.update(payload);
                    chain = digest.digest();
                }
                return new LogObject(compactor, first, payloads, chain);
            } catch (final NoSuchAlgorithmException exception) {
                throw new IllegalStateException(exception);
            }
        }

        byte[] encode() {
            final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(bytes)) {
                out.writeByte(1);
                out.writeUTF(this.compactor);
                out.writeLong(this.first);
                out.writeInt(this.payloads.size());
                for (final byte[] payload : this.payloads) {
                    out.writeInt(payload.length);
                    out.write(payload);
                }
                out.write(this.last);
            } catch (final IOException exception) {
                throw new UncheckedIOException(exception);
            }
            return bytes.toByteArray();
        }

        static LogObject decode(final byte[] bytes) {
            try (DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(bytes))) {
                assertThat(in.readByte()).isEqualTo((byte) 1);
                final String compactor = in.readUTF();
                final long first = in.readLong();
                final int count = in.readInt();
                final List<byte[]> payloads = new ArrayList<>(count);
                for (int index = 0; index < count; ++index) {
                    payloads.add(in.readNBytes(in.readInt()));
                }
                return new LogObject(compactor, first, payloads, in.readNBytes(32));
            } catch (final IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
    }
}

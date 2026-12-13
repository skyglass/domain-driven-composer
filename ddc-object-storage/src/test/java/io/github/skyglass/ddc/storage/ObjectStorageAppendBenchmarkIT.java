package io.github.skyglass.ddc.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.skyglass.ddc.testsupport.SeaweedFsFixture;

/**
 * How fast an append-only log takes events in object storage, batched the way Kafka batches records, against
 * appending them as rows to PostgreSQL with durable commits (doc/experiments/object-storage-appends.md).
 *
 * <ul>
 * <li>one conditional create per object size, the latency of one batch;</li>
 * <li>64 writers whose events a batcher gathers until its linger time or its batch size is reached, whichever comes
 * first, as Kafka's {@code linger.ms} and {@code batch.size}, then writes as one object; each writer waits for its
 * batch's object, as a client waits for its answer;</li>
 * <li>the same writers each inserting its event as a row and committing, on a PostgreSQL of its own with the default,
 * durable settings ({@code fsync} and {@code synchronous_commit} on), unlike the build's shared database.</li>
 * </ul>
 *
 * It runs only on demand, under {@code scripts/machine-lock.sh benchmark}; the results go to
 * {@code target/object-storage-benchmark/results.md}.
 */
@Tag("Benchmark")
class ObjectStorageAppendBenchmarkIT {
    private static final Path OUTPUT = Path.of("target", "object-storage-benchmark");
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final int EVENT_BYTES = 200;
    private static final int WRITERS = 64;
    private static final int EVENTS_PER_WRITER = 100;
    private static final int SIZE_REPEATS = 50;
    private static final int[] OBJECT_SIZES = { 1 << 10, 16 << 10, 256 << 10, 1 << 20, 4 << 20 };
    private static final int[] LINGER_MILLIS = { 0, 2, 5, 10, 20 };
    private static final int BATCH_BYTES = 1 << 20;
    private static final int MANY_WRITERS = 8192;
    private static final int MANY_WRITERS_EVENTS = 50;
    private static final int[] IN_FLIGHT = { 1, 4, 8 };

    private final StringBuilder report = new StringBuilder();

    @Test
    void measuresAppendsToObjectStorageAgainstPostgresql() throws Exception {
        final String bucket = SeaweedFsFixture.createBucket("append-benchmark");
        try (S3ObjectStorage storage = new S3ObjectStorage(new S3StorageSettings(SeaweedFsFixture.endpoint(), bucket,
                SeaweedFsFixture.REGION, () -> SeaweedFsFixture.ACCESS_KEY_ID, () -> SeaweedFsFixture.SECRET_ACCESS_KEY,
                TIMEOUT, TIMEOUT))) {
            this.report.append("# Appends to SeaweedFS against PostgreSQL\n\n");
            this.report.append("Events of ").append(EVENT_BYTES).append(" bytes; ").append(WRITERS)
                    .append(" writers with ").append(EVENTS_PER_WRITER).append(" events each; batch size ")
                    .append(BATCH_BYTES >> 10).append(" KiB. Latencies in milliseconds.\n\n");
            objectSizes(storage);
            batches(storage);
            throughput(storage);
        }
        postgresql();
        Files.createDirectories(OUTPUT);
        Files.writeString(OUTPUT.resolve("results.md"), this.report);
        assertThat(this.report).contains("PostgreSQL");
    }

    private void objectSizes(final ObjectStorage storage) {
        this.report.append("## One conditional create per object size\n\n| Object | p50 | p99 | MiB/s at p50 |\n|---|---|---|---|\n");
        for (final int size : OBJECT_SIZES) {
            final byte[] content = new byte[size];
            Arrays.fill(content, (byte) 'e');
            final double[] millis = new double[SIZE_REPEATS];
            for (int i = 0; i < SIZE_REPEATS; ++i) {
                final long start = System.nanoTime();
                assertThat(storage.create("size/" + size + "/" + i, content)).isEqualTo(ObjectStorage.CreateOutcome.CREATED);
                millis[i] = (System.nanoTime() - start) / 1e6;
            }
            Arrays.sort(millis);
            final double p50 = percentile(millis, 50);
            this.report.append(String.format(Locale.ROOT, "| %s | %.1f | %.1f | %.0f |%n", human(size), p50,
                    percentile(millis, 99), size / (1024.0 * 1024.0) / (p50 / 1000.0)));
        }
        this.report.append('\n');
    }

    private void batches(final ObjectStorage storage) throws Exception {
        this.report.append("""
                ## Kafka-style batches: linger or size, whichever comes first

                | Linger | save p50 | save p99 | saves/s | objects | events per object |
                |---|---|---|---|---|---|
                """);
        for (final int linger : LINGER_MILLIS) {
            try (Batcher batcher = new Batcher(storage, "linger-" + linger, Duration.ofMillis(linger), BATCH_BYTES, 1)) {
                final Run run = run(WRITERS, EVENTS_PER_WRITER, batcher::append);
                this.report.append(String.format(Locale.ROOT, "| %d ms | %.1f | %.1f | %.0f | %d | %.0f |%n", linger,
                        run.p50(), run.p99(), run.perSecond(), batcher.objects(), run.count() / (double) batcher.objects()));
            }
        }
        this.report.append('\n');
    }

    // Many writers at once, as at a million events a second: one instance's throughput into the store.
    private void throughput(final ObjectStorage storage) throws Exception {
        this.report.append("## Throughput of one instance: ").append(MANY_WRITERS)
                .append("""
                         writers, linger 5 ms, batches in flight

                        | Batches in flight | save p50 | save p99 | saves/s | MiB/s | objects | events per object |
                        |---|---|---|---|---|---|---|
                        """);
        for (final int inFlight : IN_FLIGHT) {
            try (Batcher batcher = new Batcher(storage, "in-flight-" + inFlight, Duration.ofMillis(5), BATCH_BYTES,
                    inFlight)) {
                final Run run = run(MANY_WRITERS, MANY_WRITERS_EVENTS, batcher::append);
                this.report.append(String.format(Locale.ROOT, "| %d | %.1f | %.1f | %.0f | %.0f | %d | %.0f |%n",
                        inFlight, run.p50(), run.p99(), run.perSecond(),
                        run.perSecond() * EVENT_BYTES / (1024.0 * 1024.0), batcher.objects(),
                        run.count() / (double) batcher.objects()));
            }
        }
        this.report.append('\n');
    }

    private void postgresql() throws Exception {
        try (PostgreSQLContainer database = new PostgreSQLContainer(org.testcontainers.utility.DockerImageName
                .parse("postgres:18"))) {
            database.start();
            try (Connection setup = DriverManager.getConnection(database.getJdbcUrl(), database.getUsername(),
                    database.getPassword()); Statement statement = setup.createStatement()) {
                statement.execute("CREATE TABLE event (stream_id bigint, version int, payload bytea, "
                        + "recorded_at timestamptz DEFAULT now(), PRIMARY KEY (stream_id, version))");
            }
            final List<Connection> connections = new ArrayList<>();
            for (int i = 0; i < WRITERS; ++i) {
                connections.add(DriverManager.getConnection(database.getJdbcUrl(), database.getUsername(),
                        database.getPassword()));
            }
            try {
                final Run run = runPerWriter(WRITERS, EVENTS_PER_WRITER, writer -> {
                    final Connection connection = connections.get(writer);
                    final AtomicLong version = new AtomicLong();
                    return event -> insert(connection, writer, (int) version.incrementAndGet(), event);
                });
                this.report.append("""
                        ## PostgreSQL: one row and one durable commit per save

                        | save p50 | save p99 | saves/s |
                        |---|---|---|
                        """);
                this.report.append(String.format(Locale.ROOT, "| %.1f | %.1f | %.0f |%n", run.p50(), run.p99(),
                        run.perSecond()));
            } finally {
                for (final Connection connection : connections) {
                    connection.close();
                }
            }
        }
    }

    private static CompletableFuture<Void> insert(final Connection connection, final int stream, final int version,
            final byte[] event) {
        try (PreparedStatement insert = connection
                .prepareStatement("INSERT INTO event (stream_id, version, payload) VALUES (?, ?, ?)")) {
            insert.setLong(1, stream);
            insert.setInt(2, version);
            insert.setBytes(3, event);
            insert.executeUpdate();
            return CompletableFuture.completedFuture(null);
        } catch (final SQLException exception) {
            return CompletableFuture.failedFuture(exception);
        }
    }

    @FunctionalInterface
    private interface Append {
        CompletableFuture<Void> append(byte[] event);
    }

    @FunctionalInterface
    private interface PerWriter {
        Append forWriter(int writer);
    }

    private static Run run(final int writers, final int events, final Append append) throws Exception {
        return runPerWriter(writers, events, writer -> append);
    }

    // Every writer saves its events one after the other, waiting for each answer, as a client does.
    private static Run runPerWriter(final int writerCount, final int events, final PerWriter perWriter)
            throws Exception {
        final double[] millis = new double[writerCount * events];
        final long start = System.nanoTime();
        try (ExecutorService writers = Executors.newVirtualThreadPerTaskExecutor()) {
            final List<CompletableFuture<Void>> done = new ArrayList<>();
            for (int writer = 0; writer < writerCount; ++writer) {
                final int index = writer;
                done.add(CompletableFuture.runAsync(() -> {
                    final Append append = perWriter.forWriter(index);
                    for (int event = 0; event < events; ++event) {
                        final byte[] content = event(index, event);
                        final long saved = System.nanoTime();
                        append.append(content).join();
                        millis[index * events + event] = (System.nanoTime() - saved) / 1e6;
                    }
                }, writers));
            }
            CompletableFuture.allOf(done.toArray(CompletableFuture[]::new)).get(10, TimeUnit.MINUTES);
        }
        final double seconds = (System.nanoTime() - start) / 1e9;
        Arrays.sort(millis);
        return new Run(percentile(millis, 50), percentile(millis, 99), millis.length / seconds, millis.length);
    }

    private static byte[] event(final int writer, final int event) {
        final byte[] content = new byte[EVENT_BYTES];
        Arrays.fill(content, (byte) ' ');
        final byte[] key = (writer + "/" + event + ";").getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(key, 0, content, 0, key.length);
        return content;
    }

    private static double percentile(final double[] sorted, final int percent) {
        return sorted[Math.min(sorted.length - 1, (int) Math.ceil(percent / 100.0 * sorted.length) - 1)];
    }

    private static String human(final int bytes) {
        return bytes >= 1 << 20 ? (bytes >> 20) + " MiB" : (bytes >> 10) + " KiB";
    }

    private record Run(double p50, double p99, double perSecond, int count) {
    }

    /**
     * Gathers events until its linger time passed since the batch's first event, or until the batch reaches its size,
     * then writes the batch as one object; up to its number of senders write batches at once while the next gathers, as
     * a Kafka producer does with {@code max.in.flight.requests}.
     */
    private static final class Batcher implements AutoCloseable {
        private final ObjectStorage storage;
        private final String prefix;
        private final long lingerNanos;
        private final int batchBytes;
        private final List<Thread> senders = new ArrayList<>();
        private final Object lock = new Object();
        private ByteArrayOutputStream batch = new ByteArrayOutputStream();
        private List<CompletableFuture<Void>> waiting = new ArrayList<>();
        private long firstEventNanos;
        private long objects;
        private volatile boolean closed;

        Batcher(final ObjectStorage storage, final String prefix, final Duration linger, final int batchBytes,
                final int inFlight) {
            this.storage = storage;
            this.prefix = prefix;
            this.lingerNanos = linger.toNanos();
            this.batchBytes = batchBytes;
            for (int i = 0; i < inFlight; ++i) {
                this.senders.add(Thread.ofPlatform().name("batcher-" + prefix + "-" + i).start(this::send));
            }
        }

        CompletableFuture<Void> append(final byte[] event) {
            final CompletableFuture<Void> answer = new CompletableFuture<>();
            synchronized (this.lock) {
                if (this.waiting.isEmpty()) {
                    this.firstEventNanos = System.nanoTime();
                }
                this.batch.writeBytes(event);
                this.waiting.add(answer);
                this.lock.notifyAll();
            }
            return answer;
        }

        long objects() {
            synchronized (this.lock) {
                return this.objects;
            }
        }

        private void send() {
            while (!this.closed) {
                final byte[] content;
                final List<CompletableFuture<Void>> answers;
                final long number;
                synchronized (this.lock) {
                    while (!this.closed && !ready()) {
                        waitForMore();
                    }
                    if (this.waiting.isEmpty()) {
                        continue;
                    }
                    content = this.batch.toByteArray();
                    answers = this.waiting;
                    this.batch = new ByteArrayOutputStream();
                    this.waiting = new ArrayList<>();
                    number = ++this.objects;
                }
                try {
                    this.storage.create(this.prefix + "/" + number, content);
                    answers.forEach(answer -> answer.complete(null));
                } catch (final RuntimeException exception) {
                    answers.forEach(answer -> answer.completeExceptionally(exception));
                }
            }
        }

        private boolean ready() {
            return !this.waiting.isEmpty() && (this.batch.size() >= this.batchBytes
                    || System.nanoTime() - this.firstEventNanos >= this.lingerNanos);
        }

        private void waitForMore() {
            try {
                if (this.waiting.isEmpty()) {
                    this.lock.wait(100);
                } else {
                    final long left = this.lingerNanos - (System.nanoTime() - this.firstEventNanos);
                    this.lock.wait(Math.max(1, TimeUnit.NANOSECONDS.toMillis(left)), 0);
                }
            } catch (final InterruptedException _) {
                Thread.currentThread().interrupt();
                this.closed = true;
            }
        }

        @Override
        public void close() {
            this.closed = true;
            synchronized (this.lock) {
                this.lock.notifyAll();
            }
            try {
                for (final Thread sender : this.senders) {
                    sender.join();
                }
            } catch (final InterruptedException _) {
                Thread.currentThread().interrupt();
            }
        }
    }
}

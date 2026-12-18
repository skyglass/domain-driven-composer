package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SSLContext;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;
import org.testcontainers.postgresql.PostgreSQLContainer;

import net.skycomposer.sgc.database.spi.DatabaseProvider;
import net.skycomposer.sgc.database.spi.LoginCredentials;
import net.skycomposer.sgc.database.spi.ProviderEndpoint;
import net.skycomposer.sgc.database.spi.ReferenceEndpoint;
import net.skycomposer.sgc.gateway.Secret;
import net.skycomposer.sgc.gateway.TrustedCertificates;
import net.skycomposer.sgc.gateway.logapply.application.service.BufferedBatchApplierUseCase;
import net.skycomposer.sgc.gateway.logapply.domain.BufferedApplyBatch;
import net.skycomposer.sgc.gateway.operations.internal.adapter.raft.InstanceGroupPeers;
import net.skycomposer.sgc.gateway.operations.internal.adapter.raft.InstanceGroupSharedEntries;
import net.skycomposer.sgc.gateway.writeintake.domain.AsynchronousTransaction;
import net.skycomposer.sgc.storage.ObjectStorage;
import net.skycomposer.sgc.storage.S3ObjectStorage;
import net.skycomposer.sgc.storage.S3StorageSettings;
import net.skycomposer.sgc.testsupport.SeaweedFsFixture;
import net.skycomposer.sgc.testsupport.SharedTestDatabase;
import net.skycomposer.sgc.testsupport.TestCertificateAuthority;

/**
 * Measures the buffered asynchronous writes of ADR-149 (backlog 014.7): the answer latency of asynchronous transactions
 * written to the write log on SeaweedFS by flush interval, and the apply throughput of the batched apply with a
 * savepoint per transaction against the same inserts without savepoints. Results go to
 * {@code doc/experiments/buffered-asynchronous-writes.md}.
 */
@Tag("Benchmark")
class BufferedWritesBenchmarkIT {
    private static final Duration WAIT = Duration.ofSeconds(60);
    private static final int WRITERS = 64;
    private static final int PER_WRITER = 100;
    private static final DatabaseProvider POSTGRESQL = ServiceLoader.load(DatabaseProvider.class).stream()
            .map(ServiceLoader.Provider::get).filter(provider -> "postgresql".equals(provider.name())).findFirst()
            .orElseThrow();

    private final String suffix = UUID.randomUUID().toString().replace("-", "").toLowerCase(Locale.ROOT);
    private final String schema = "transfers_" + this.suffix;
    private final String plain = "plain_" + this.suffix;
    private final String applySchema = "apply_" + this.suffix;

    @BeforeEach
    void schemasOfItsOwn() throws SQLException {
        dba("CREATE SCHEMA " + this.schema, "CREATE SCHEMA " + this.plain, "CREATE SCHEMA " + this.applySchema,
                "CREATE TABLE " + this.schema + ".transfer (id integer PRIMARY KEY, amount integer NOT NULL)",
                "CREATE TABLE " + this.plain + ".transfer (id integer PRIMARY KEY, amount integer NOT NULL)");
    }

    @AfterEach
    void dropTheSchemas() throws SQLException {
        SharedTestDatabase.dropSchemas(this.schema, this.plain, this.applySchema);
    }

    @Test
    void measuresTheAnswerLatencyAndTheApplyThroughput(@TempDir final Path directory) throws Exception {
        System.out.println("BENCH load average before: " + loadAverage());
        final ObjectStorage storage = new S3ObjectStorage(new S3StorageSettings(SeaweedFsFixture.endpoint(),
                SeaweedFsFixture.createBucket("buffered-writes-benchmark"), SeaweedFsFixture.REGION,
                () -> SeaweedFsFixture.ACCESS_KEY_ID, () -> SeaweedFsFixture.SECRET_ACCESS_KEY, Duration.ofSeconds(5),
                Duration.ofSeconds(30)));
        System.out.println("BENCH | Flush interval | Transactions | p50 ms | p99 ms | p99 ms after each writer's first | max ms "
                + "| transactions/s |");
        int next = 1;
        try (InstanceGroupPeers peers = InstanceGroupPeers.alone(directory.resolve("group"))) {
            final BufferedWriteLogPositions positions = start(peers);
            firstWriteIntoTheNewBucket(storage, peers, positions, next++);
            // a warm-up round of the storage, the instance group, and the JIT, not reported
            next = answers(storage, peers, positions, Duration.ofMillis(2), next, false);
            for (final Duration interval : List.of(Duration.ofMillis(1), Duration.ofMillis(2), Duration.ofMillis(5),
                    Duration.ofMillis(10))) {
                next = answers(storage, peers, positions, interval, next, true);
            }
            System.out.println("BENCH | Apply | Transactions | Batches | seconds | transactions/s |");
            final BufferedBatchApplierUseCase applier = applier(storage, peers, positions);
            final long started = System.nanoTime();
            int applied = 0;
            int runs = 0;
            while (applied < next - 1 && runs < 1_000) {
                applied += applier.applyAll().applied();
                ++runs;
            }
            report("with a savepoint per transaction (the gateway)", applied, applied / 100,
                    System.nanoTime() - started);
        }
        final int count = next - 1;
        for (final Plain variant : Plain.values()) {
            dba("TRUNCATE " + this.plain + ".transfer");
            final long started = System.nanoTime();
            plainInserts(count, variant);
            report(variant.title, count, count / 100, System.nanoTime() - started);
        }
        System.out.println("BENCH load average after: " + loadAverage());
    }

    /** The first write into a bucket created just before, which no object has reached yet. */
    private void firstWriteIntoTheNewBucket(final ObjectStorage storage, final InstanceGroupPeers peers,
            final BufferedWriteLogPositions positions, final int id) {
        try (ObjectStorageBufferedWriteLog log = new ObjectStorageBufferedWriteLog(storage, peers.sharedEntries("gw-1"),
                positions, new ObjectStorageBufferedWriteLog.Settings(Duration.ofMillis(2), 1 << 20,
                        Duration.ofSeconds(30)), task -> Thread.ofVirtual().start(task), new SimpleAsyncTaskScheduler())) {
            final long sent = System.nanoTime();
            log.append(deposit(id)).orTimeout(WAIT.toSeconds(), TimeUnit.SECONDS).join();
            System.out.printf(Locale.ROOT, "BENCH first write into a new bucket: %.1f ms%n", millis(System.nanoTime() - sent));
        }
    }

    private int answers(final ObjectStorage storage, final InstanceGroupPeers peers,
            final BufferedWriteLogPositions positions, final Duration interval, final int first, final boolean reported) {
        final List<Long> latencies = Collections.synchronizedList(new ArrayList<>());
        final List<Long> afterFirst = Collections.synchronizedList(new ArrayList<>());
        final long started;
        try (ObjectStorageBufferedWriteLog log = new ObjectStorageBufferedWriteLog(storage, peers.sharedEntries("gw-1"),
                positions, new ObjectStorageBufferedWriteLog.Settings(interval, 1 << 20, Duration.ofSeconds(30)),
                task -> Thread.ofVirtual().start(task), new SimpleAsyncTaskScheduler())) {
            started = System.nanoTime();
            final List<CompletableFuture<Void>> writers = new ArrayList<>();
            for (int writer = 0; writer < WRITERS; ++writer) {
                final int from = first + writer * PER_WRITER;
                writers.add(CompletableFuture.runAsync(() -> {
                    for (int id = from; id < from + PER_WRITER; ++id) {
                        final long sent = System.nanoTime();
                        log.append(deposit(id)).orTimeout(WAIT.toSeconds(), TimeUnit.SECONDS).join();
                        latencies.add(System.nanoTime() - sent);
                        if (id > from) {
                            afterFirst.add(System.nanoTime() - sent);
                        }
                    }
                }, task -> Thread.ofVirtual().start(task)));
            }
            writers.forEach(CompletableFuture::join);
        }
        final long elapsed = System.nanoTime() - started;
        final List<Long> sorted = latencies.stream().sorted().toList();
        if (!reported) {
            return first + WRITERS * PER_WRITER;
        }
        final List<Long> later = afterFirst.stream().sorted().toList();
        System.out.printf(Locale.ROOT, "BENCH | %d ms | %d | %.1f | %.1f | %.1f | %.1f | %.0f |%n",
                interval.toMillis(), sorted.size(), millis(sorted.get(sorted.size() / 2)),
                millis(sorted.get(sorted.size() * 99 / 100)), millis(later.get(later.size() * 99 / 100)),
                millis(sorted.getLast()), sorted.size() / (elapsed / 1e9));
        return first + WRITERS * PER_WRITER;
    }

    /** The same inserts in plain JDBC, one commit per 100, adding the gateway's steps one by one. */
    private enum Plain {
        NOTHING_ELSE("plain JDBC, no savepoints"),
        SAVEPOINTS("plain JDBC, a savepoint per transaction"),
        SAVEPOINTS_AND_SEARCH_PATH("plain JDBC, a savepoint and set_config(search_path) per transaction");

        private final String title;

        Plain(final String title) {
            this.title = title;
        }
    }

    private void plainInserts(final int count, final Plain variant) throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba(); PreparedStatement insert = dba.prepareStatement(
                "INSERT INTO " + this.plain + ".transfer (id, amount) VALUES (?, ?)");
                PreparedStatement searchPath = dba.prepareStatement("SELECT set_config('search_path', ?, true)");
                Statement savepoints = dba.createStatement()) {
            dba.setAutoCommit(false);
            for (int id = 1; id <= count; ++id) {
                if (variant != Plain.NOTHING_ELSE) {
                    savepoints.execute("SAVEPOINT sgc_apply_member");
                }
                if (variant == Plain.SAVEPOINTS_AND_SEARCH_PATH) {
                    searchPath.setString(1, this.plain);
                    searchPath.execute();
                }
                insert.setInt(1, id);
                insert.setInt(2, 10);
                insert.executeUpdate();
                if (variant != Plain.NOTHING_ELSE) {
                    savepoints.execute("RELEASE SAVEPOINT sgc_apply_member");
                }
                if (id % 100 == 0) {
                    dba.commit();
                }
            }
            dba.commit();
        }
    }

    private static void report(final String apply, final int transactions, final int batches, final long nanos) {
        System.out.printf(Locale.ROOT, "BENCH | %s | %d | %d | %.2f | %.0f |%n", apply, transactions, batches,
                nanos / 1e9, transactions / (nanos / 1e9));
    }

    private static double millis(final long nanos) {
        return nanos / 1e6;
    }

    private static String loadAverage() {
        try {
            return Files.readString(Path.of("/proc/loadavg")).trim();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static BufferedWriteLogPositions start(final InstanceGroupPeers peers) {
        final AtomicReference<BufferedWriteLogPositions> current = new AtomicReference<>();
        peers.with(() -> {
            current.set(new BufferedWriteLogPositions());
            return InstanceGroupSharedEntries.applier(current.get());
        }).alsoWith(() -> List.of(InstanceGroupSharedEntries.applier(
                new BufferedWriteAppliedPositions(current.get()))));
        peers.start("gw-1");
        assertThat(peers.awaitLeader(WAIT)).isPresent();
        return current.get();
    }

    private BufferedBatchApplierUseCase applier(final ObjectStorage storage, final InstanceGroupPeers peers,
            final BufferedWriteLogPositions positions) {
        final var entries = peers.sharedEntries("gw-1");
        return new BufferedBatchApplierUseCase(new ObjectStorageLoggedAsynchronousWrites(storage, positions, entries,
                Clock.systemUTC()), reference -> Optional.of(POSTGRESQL.logApplier().orElseThrow().open(endpoint(),
                        new LoginCredentials.Password(SharedTestDatabase.DBA,
                                SharedTestDatabase.container().getPassword().toCharArray()),
                        this.applySchema)),
                entries::term, new BufferedApplyBatch.Limits(100, 1_000, 8_000_000),
                (reference, measured, done, duration) -> {
                    // measured here as a whole
                }, deadLetter -> {
                    // none expected
                }, new net.skycomposer.sgc.gateway.logapply.application.service.InMemoryBufferedRegistrations());
    }

    private static ProviderEndpoint endpoint() {
        final PostgreSQLContainer database = SharedTestDatabase.container();
        try {
            final SSLContext tls = TrustedCertificates.context(Secret.of(Files.readString(TestCertificateAuthority
                    .shared().caCertificate())), "the test authority");
            return new ProviderEndpoint(new ReferenceEndpoint("rewind-bank", "localhost",
                    database.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT), database.getDatabaseName()), tls,
                    Duration.ofSeconds(10));
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private AsynchronousTransaction deposit(final int id) {
        return new AsynchronousTransaction("rewind-bank", this.schema, List.of(new AsynchronousTransaction.Write(
                "INSERT INTO transfer (id, amount) VALUES ($1, $2)", List.of(String.valueOf(id), "10"))),
                Optional.empty(), "\"" + this.schema + "\"", "teller");
    }

    private static void dba(final String... statements) throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba(); Statement statement = dba.createStatement()) {
            for (final String sql : statements) {
                statement.execute(sql);
            }
        }
    }
}

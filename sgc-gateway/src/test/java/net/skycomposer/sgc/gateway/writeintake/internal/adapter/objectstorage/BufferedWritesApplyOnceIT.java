package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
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
import net.skycomposer.sgc.gateway.writeintake.domain.BufferAcceptance;
import net.skycomposer.sgc.storage.FileSystemObjectStorage;
import net.skycomposer.sgc.testsupport.SharedTestDatabase;
import net.skycomposer.sgc.testsupport.TestCertificateAuthority;

/**
 * Asynchronous writes through the instance group's write log, applied by the batched apply to the shared PostgreSQL
 * (ADR-149, ADR-210): an answered write survives a crash and is applied once after the restart, and two instances
 * that write one schema's log at once, a resend included, get every transaction applied once. A thousand answered
 * writes commit nothing in the database before the apply, and one commit per batch at it.
 */
@Tag("Slow")
class BufferedWritesApplyOnceIT {
    private static final Duration WAIT = Duration.ofSeconds(30);
    private static final DatabaseProvider POSTGRESQL = ServiceLoader.load(DatabaseProvider.class).stream()
            .map(ServiceLoader.Provider::get).filter(provider -> "postgresql".equals(provider.name())).findFirst()
            .orElseThrow();

    private final String suffix = UUID.randomUUID().toString().replace("-", "").toLowerCase(Locale.ROOT);
    private final String schema = "transfers_" + this.suffix;
    private final String applySchema = "apply_" + this.suffix;

    @BeforeEach
    void schemasOfItsOwn() throws SQLException {
        dba("CREATE SCHEMA " + this.schema, "CREATE SCHEMA " + this.applySchema,
                "CREATE TABLE " + this.schema + ".transfer (id integer PRIMARY KEY, amount integer NOT NULL)");
    }

    @AfterEach
    void dropTheSchemas() throws SQLException {
        SharedTestDatabase.dropSchemas(this.schema, this.applySchema);
    }

    // [itest -> dsn~batched-apply-isolates-a-failing-transaction~1]
    @Test
    void aWriteAnsweredBeforeACrashIsAppliedOnceAfterTheRestart(@TempDir final Path directory) throws Exception {
        final FileSystemObjectStorage storage = new FileSystemObjectStorage(directory.resolve("bucket"));
        try (InstanceGroupPeers peers = InstanceGroupPeers.alone(directory.resolve("group"))) {
            final BufferedWriteLogPositions positions = start(peers, List.of("gw-1"));
            try (ObjectStorageBufferedWriteLog log = log(storage, peers, "gw-1", positions)) {
                for (int id = 1; id <= 2; ++id) {
                    log.append(deposit(id, Optional.empty())).orTimeout(20, TimeUnit.SECONDS).join();
                }
                assertThat(applier(storage, peers, "gw-1", positions, 100).applyAll().applied()).isEqualTo(2);
                // answered, then the instance stops before the apply takes it
                log.append(deposit(3, Optional.empty())).orTimeout(20, TimeUnit.SECONDS).join();
            }
        }
        try (InstanceGroupPeers peers = InstanceGroupPeers.alone(directory.resolve("group"))) {
            final BufferedWriteLogPositions positions = start(peers, List.of("gw-1"));
            assertThat(InstanceGroupPeers.await(() -> positions.lastPosition("rewind-bank", this.schema) == 3, WAIT))
                    .isTrue();
            final BufferedBatchApplierUseCase restarted = applier(storage, peers, "gw-1", positions, 100);
            assertThat(restarted.applyAll().applied()).isEqualTo(1);
            assertThat(restarted.applyAll().applied()).isZero();
        }
        assertThat(rows()).containsExactly(1, 2, 3);
    }

    // [itest -> dsn~batched-apply-isolates-a-failing-transaction~1]
    @Test
    void twoInstancesWritingOneSchemasLogAtOnceGetEveryTransactionAppliedOnce(@TempDir final Path directory)
            throws Exception {
        final FileSystemObjectStorage storage = new FileSystemObjectStorage(directory.resolve("bucket"));
        try (InstanceGroupPeers peers = InstanceGroupPeers.of(directory.resolve("group"), 3,
                TestCertificateAuthority.instances())) {
            final List<String> ids = List.of("gw-1", "gw-2", "gw-3");
            final BufferedWriteLogPositions positions = start(peers, ids);
            final List<CompletableFuture<BufferAcceptance>> answers = new ArrayList<>();
            try (ObjectStorageBufferedWriteLog one = log(storage, peers, ids.get(0), positions);
                    ObjectStorageBufferedWriteLog two = log(storage, peers, ids.get(1), positions)) {
                for (int id = 1; id <= 200; ++id) {
                    answers.add((id % 2 == 0 ? one : two).append(deposit(id, Optional.empty())));
                }
                // a client resends deposit 201 through the other instance with the same idempotency key
                answers.add(one.append(deposit(201, Optional.of("pay-201"))));
                answers.add(two.append(deposit(201, Optional.of("pay-201"))));
                answers.forEach(answer -> answer.orTimeout(WAIT.toSeconds(), TimeUnit.SECONDS).join());
            }
            final String leader = peers.awaitLeader(WAIT).orElseThrow();
            final BufferedBatchApplierUseCase applier = applier(storage, peers, leader, positions, 100);
            int applied = 0;
            for (int run = 0; run < 10 && applied < 201; ++run) {
                applied += applier.applyAll().applied();
            }
            assertThat(applied).isEqualTo(201);
            assertThat(applier.applyAll().applied()).isZero();
        }
        assertThat(rows()).hasSize(201).doesNotHaveDuplicates();
    }

    // [itest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void aThousandAsynchronousWritesCommitNothingAtIntakeAndOncePerBatchAtTheApply(@TempDir final Path directory)
            throws Exception {
        // each row records the top-level transaction that wrote it, also from inside a savepoint
        dba("ALTER TABLE " + this.schema + ".transfer ADD COLUMN written_in bigint DEFAULT txid_current()");
        final FileSystemObjectStorage storage = new FileSystemObjectStorage(directory.resolve("bucket"));
        try (InstanceGroupPeers peers = InstanceGroupPeers.alone(directory.resolve("group"))) {
            final BufferedWriteLogPositions positions = start(peers, List.of("gw-1"));
            final List<CompletableFuture<BufferAcceptance>> answers = new ArrayList<>();
            try (ObjectStorageBufferedWriteLog log = log(storage, peers, "gw-1", positions)) {
                for (int id = 1; id <= 1_000; ++id) {
                    answers.add(log.append(deposit(id, Optional.empty())));
                }
                answers.forEach(answer -> answer.orTimeout(WAIT.toSeconds(), TimeUnit.SECONDS).join());
            }
            assertThat(commits()).as("database commits after every answer, before the apply").isZero();

            final BufferedBatchApplierUseCase applier = applier(storage, peers, "gw-1", positions, 100);
            int applied = 0;
            for (int run = 0; run < 20 && applied < 1_000; ++run) {
                applied += applier.applyAll().applied();
            }
            assertThat(applied).isEqualTo(1_000);
        }
        assertThat(rows()).hasSize(1_000);
        assertThat(commits()).as("one commit per batch of at most 100 transactions").isEqualTo(10);
    }

    private long commits() throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba(); Statement statement = dba.createStatement();
                ResultSet result = statement.executeQuery("SELECT count(DISTINCT written_in) FROM " + this.schema
                        + ".transfer")) {
            result.next();
            return result.getLong(1);
        }
    }

    private static BufferedWriteLogPositions start(final InstanceGroupPeers peers, final List<String> ids) {
        final AtomicReference<BufferedWriteLogPositions> current = new AtomicReference<>();
        final List<BufferedWriteLogPositions> all = new ArrayList<>();
        peers.with(() -> {
            current.set(new BufferedWriteLogPositions());
            all.add(current.get());
            return InstanceGroupSharedEntries.applier(current.get());
        }).alsoWith(() -> List.of(InstanceGroupSharedEntries.applier(
                new BufferedWriteAppliedPositions(current.get()))));
        ids.forEach(peers::start);
        assertThat(peers.awaitLeader(WAIT)).isPresent();
        // every peer applies the same entries; the first one's state stands for the group
        return all.getFirst();
    }

    private static ObjectStorageBufferedWriteLog log(final FileSystemObjectStorage storage,
            final InstanceGroupPeers peers, final String id, final BufferedWriteLogPositions positions) {
        return new ObjectStorageBufferedWriteLog(storage, peers.sharedEntries(id), positions,
                new ObjectStorageBufferedWriteLog.Settings(Duration.ofMillis(2), 1 << 20, Duration.ofSeconds(10)),
                task -> Thread.ofVirtual().start(task), new SimpleAsyncTaskScheduler());
    }

    private BufferedBatchApplierUseCase applier(final FileSystemObjectStorage storage, final InstanceGroupPeers peers,
            final String id, final BufferedWriteLogPositions positions, final int maxTransactions) {
        final var entries = peers.sharedEntries(id);
        return new BufferedBatchApplierUseCase(new ObjectStorageLoggedAsynchronousWrites(storage, positions, entries,
                Clock.systemUTC()), reference -> Optional.of(POSTGRESQL.logApplier().orElseThrow().open(endpoint(),
                        new LoginCredentials.Password(SharedTestDatabase.DBA,
                                SharedTestDatabase.container().getPassword().toCharArray()),
                        this.applySchema)),
                entries::term, new BufferedApplyBatch.Limits(maxTransactions, 1_000, 8_000_000),
                (reference, measured, done, duration) -> {
                    // not measured here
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
            throw new IllegalStateException(exception);
        }
    }

    private AsynchronousTransaction deposit(final int id, final Optional<String> key) {
        return new AsynchronousTransaction("rewind-bank", this.schema, List.of(new AsynchronousTransaction.Write(
                "INSERT INTO transfer (id, amount) VALUES ($1, $2)", List.of(String.valueOf(id), "10"))), key,
                "\"" + this.schema + "\"", "teller");
    }

    private List<Integer> rows() throws SQLException {
        final List<Integer> ids = new ArrayList<>();
        try (Connection dba = SharedTestDatabase.asDba(); Statement statement = dba.createStatement();
                ResultSet result = statement.executeQuery("SELECT id FROM " + this.schema + ".transfer ORDER BY id")) {
            while (result.next()) {
                ids.add(result.getInt(1));
            }
        }
        return ids;
    }

    private static void dba(final String... statements) throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba(); Statement statement = dba.createStatement()) {
            for (final String sql : statements) {
                statement.execute(sql);
            }
        }
    }
}

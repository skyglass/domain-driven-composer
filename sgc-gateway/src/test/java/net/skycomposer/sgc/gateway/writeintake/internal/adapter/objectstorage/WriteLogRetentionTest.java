package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;

import net.skycomposer.sgc.gateway.LeaderJobFailure;
import net.skycomposer.sgc.gateway.LeaderJobFailureScope;
import net.skycomposer.sgc.gateway.writeintake.domain.AsynchronousTransaction;
import net.skycomposer.sgc.storage.FileSystemObjectStorage;
import net.skycomposer.sgc.storage.ObjectStorage;
import net.skycomposer.sgc.storage.ObjectStorageUnavailableException;

class WriteLogRetentionTest {
    private static final Instant START = Instant.parse("2026-12-16T00:00:00Z");
    private static final Duration RETENTION = Duration.ofHours(1);

    private final AtomicReference<Instant> now = new AtomicReference<>(START);
    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(final ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return WriteLogRetentionTest.this.now.get();
        }
    };

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void removesAnAppliedBatchAndAnOrphanAfterTheRetentionAndKeepsWhatIsStillRead(@TempDir final Path bucket)
            throws LeaderJobFailure {
        final FileSystemObjectStorage storage = new FileSystemObjectStorage(bucket);
        final BufferedWriteLogPositions positions = new BufferedWriteLogPositions();
        final var group = new ObjectStorageBufferedWriteLogTest.OneProcessGroup("gw-1", List.of(positions),
                new AtomicLong());
        try (ObjectStorageBufferedWriteLog log = new ObjectStorageBufferedWriteLog(storage, group, positions,
                new ObjectStorageBufferedWriteLog.Settings(Duration.ofMillis(1), 1, Duration.ofSeconds(2)),
                task -> Thread.ofVirtual().start(task), new SimpleAsyncTaskScheduler())) {
            for (final String id : List.of("1", "2")) {
                log.append(deposit(id)).orTimeout(10, TimeUnit.SECONDS).join();
            }
        }
        final List<String> batches = storage.list("intake/");
        assertThat(batches).hasSize(2);
        storage.create("intake/gw-9/1/1", new byte[] { 1 });
        final SimpleMeterRegistry registry = new SimpleMeterRegistry();
        final WriteLogRetention retention = new WriteLogRetention(() -> storage, () -> group, positions, RETENTION,
                this.clock, registry);
        final ObjectStorageLoggedAsynchronousWrites logged = new ObjectStorageLoggedAsynchronousWrites(storage,
                positions, group, this.clock);

        logged.applied("rewind-bank", "transfers", 1);
        retention.run();
        assertThat(storage.list("intake/")).hasSize(3);

        this.now.set(START.plus(RETENTION));
        retention.run();
        assertThat(storage.list("intake/")).containsExactly(batches.get(1));
        assertThat(positions.known(batches.getFirst())).isFalse();
        assertThat(logged.after("rewind-bank", "transfers", 1, 10)).hasSize(1);
        assertThat(registry.counter("sgc.buffer.retention.removed", "kind", "applied").count()).isEqualTo(1);
        assertThat(registry.counter("sgc.buffer.retention.removed", "kind", "orphan").count()).isEqualTo(1);

        logged.applied("rewind-bank", "transfers", 2);
        retention.run();
        assertThat(storage.list("intake/")).hasSize(1);
        this.now.set(START.plus(RETENTION.multipliedBy(2)));
        retention.run();
        assertThat(storage.list("intake/")).isEmpty();
    }

    @Test
    void waitsForObjectStorageAndTheInstanceGroupAndAppliesTheRemovals() throws LeaderJobFailure {
        final BufferedWriteLogPositions positions = new BufferedWriteLogPositions();
        positions.apply(1, new IntakeBatch("intake/gw-1/1/1", List.of()).metadata());
        assertThat(positions.known("intake/gw-1/1/1")).isTrue();
        final WriteLogRetention retention = new WriteLogRetention(() -> null, () -> null, positions, RETENTION,
                this.clock, new SimpleMeterRegistry());
        retention.run();
        assertThat(retention.kind()).isEqualTo("buffered-write-removed");
        retention.apply(2, WriteLogRetention.entry("intake/gw-1/1/1"));
        assertThat(positions.known("intake/gw-1/1/1")).isFalse();
        assertThat(retention.snapshot()).isEmpty();
        retention.restore(new byte[0]);
    }

    @Test
    void reportsAnUnreachableObjectStorageAsADependencyFailure() {
        final ObjectStorage unreachable = (ObjectStorage) java.lang.reflect.Proxy.newProxyInstance(
                ObjectStorage.class.getClassLoader(), new Class<?>[] { ObjectStorage.class }, (proxy, method, args) -> {
                    throw new ObjectStorageUnavailableException(ObjectStorage.BucketState.values()[0], "down");
                });
        final BufferedWriteLogPositions positions = new BufferedWriteLogPositions();
        final var group = new ObjectStorageBufferedWriteLogTest.OneProcessGroup("gw-1", List.of(positions),
                new AtomicLong());
        final WriteLogRetention retention = new WriteLogRetention(() -> unreachable, () -> group, positions, RETENTION,
                this.clock, new SimpleMeterRegistry());
        assertThatThrownBy(retention::run).isInstanceOfSatisfying(LeaderJobFailure.class,
                failure -> assertThat(failure.scope()).isEqualTo(LeaderJobFailureScope.DEPENDENCY));
    }

    private static AsynchronousTransaction deposit(final String id) {
        return new AsynchronousTransaction("rewind-bank", "transfers", List.of(new AsynchronousTransaction.Write(
                "INSERT INTO transfer (id) VALUES ($1)", Arrays.asList(id))), Optional.empty(), "\"transfers\"",
                "teller");
    }
}

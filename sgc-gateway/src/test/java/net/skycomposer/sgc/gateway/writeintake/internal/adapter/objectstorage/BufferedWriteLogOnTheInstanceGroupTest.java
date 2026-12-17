package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import static net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage.IntakeBatchTest.transaction;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;

import net.skycomposer.sgc.gateway.operations.internal.adapter.raft.InstanceGroupPeers;
import net.skycomposer.sgc.gateway.operations.internal.adapter.raft.InstanceGroupSharedEntries;
import net.skycomposer.sgc.gateway.writeintake.domain.BufferAcceptance;
import net.skycomposer.sgc.storage.FileSystemObjectStorage;
import net.skycomposer.sgc.testsupport.TestCertificateAuthority;

/**
 * The buffered write log on the instance group's peers in one process (ADR-149, ADR-196): what two instances write
 * concurrently, each proposing through the group, and what a restarted instance still knows.
 */
class BufferedWriteLogOnTheInstanceGroupTest {
    private static final Duration WAIT = Duration.ofSeconds(20);
    private static final Executor THREADS = task -> Thread.ofVirtual().start(task);
    private static final TaskScheduler TIMER = new SimpleAsyncTaskScheduler();

    private static Map<String, BufferedWriteLogPositions> start(final InstanceGroupPeers peers, final int count) {
        final AtomicReference<BufferedWriteLogPositions> current = new AtomicReference<>();
        peers.with(() -> {
            current.set(new BufferedWriteLogPositions());
            return InstanceGroupSharedEntries.applier(current.get());
        });
        final Map<String, BufferedWriteLogPositions> positions = new LinkedHashMap<>();
        for (int number = 1; number <= count; ++number) {
            final String id = "gw-" + number;
            peers.start(id);
            positions.put(id, current.get());
        }
        assertThat(peers.awaitLeader(WAIT)).isPresent();
        return positions;
    }

    private static ObjectStorageBufferedWriteLog log(final FileSystemObjectStorage storage,
            final InstanceGroupPeers peers, final String id, final BufferedWriteLogPositions positions) {
        return new ObjectStorageBufferedWriteLog(storage, peers.sharedEntries(id), positions,
                new ObjectStorageBufferedWriteLog.Settings(Duration.ofMillis(2), 1 << 20, Duration.ofSeconds(5)),
                THREADS, TIMER);
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Tag("Slow")
    @Test
    void twoInstancesWritingOneLogThroughTheGroupLoseNoTransactionAndDuplicateNone(@TempDir final Path directory) {
        final FileSystemObjectStorage storage = new FileSystemObjectStorage(directory.resolve("bucket"));
        try (InstanceGroupPeers peers = InstanceGroupPeers.of(directory.resolve("group"), 3,
                TestCertificateAuthority.instances())) {
            final Map<String, BufferedWriteLogPositions> positions = start(peers, 3);
            final List<String> writers = peers.ids().subList(0, 2);
            try (ObjectStorageBufferedWriteLog one = log(storage, peers, writers.get(0), positions.get(writers.get(0)));
                    ObjectStorageBufferedWriteLog two = log(storage, peers, writers.get(1),
                            positions.get(writers.get(1)))) {
                final List<CompletableFuture<BufferAcceptance>> answers = new ArrayList<>();
                for (int number = 0; number < 100; ++number) {
                    answers.add((number % 2 == 0 ? one : two).append(transaction("transfers", null)));
                }
                answers.add(one.append(transaction("transfers", "pay-4711")));
                answers.add(two.append(transaction("transfers", "pay-4711")));
                final List<BufferAcceptance> accepted = answers.stream()
                        .map(answer -> answer.orTimeout(WAIT.toSeconds(), TimeUnit.SECONDS).join()).toList();

                assertThat(accepted.getLast().transactionId()).isEqualTo(accepted.get(100).transactionId());
                assertThat(accepted.subList(100, 102)).extracting(BufferAcceptance::resend).containsOnlyOnce(true);
                final List<String> logged = accepted.stream().filter(acceptance -> !acceptance.resend())
                        .map(BufferAcceptance::transactionId).toList();
                for (final BufferedWriteLogPositions peer : positions.values()) {
                    assertThat(InstanceGroupPeers.await(
                            () -> peer.lastPosition("rewind-bank", "transfers") == 101, WAIT)).isTrue();
                    assertThat(peer.committedAfter("rewind-bank", "transfers", 0, 1_000))
                            .extracting(BufferedWriteLogPositions.Committed::transactionId)
                            .containsExactlyInAnyOrderElementsOf(logged).doesNotHaveDuplicates()
                            .containsExactlyElementsOf(positions.get(writers.get(0))
                                    .committedAfter("rewind-bank", "transfers", 0, 1_000).stream()
                                    .map(BufferedWriteLogPositions.Committed::transactionId).toList());
                }
            }
        }
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void aRestartedInstanceKeepsEveryAnsweredTransactionAndItsKey(@TempDir final Path directory) {
        final FileSystemObjectStorage storage = new FileSystemObjectStorage(directory.resolve("bucket"));
        final BufferAcceptance answered;
        try (InstanceGroupPeers peers = InstanceGroupPeers.alone(directory.resolve("group"))) {
            final BufferedWriteLogPositions positions = start(peers, 1).get("gw-1");
            try (ObjectStorageBufferedWriteLog log = log(storage, peers, "gw-1", positions)) {
                answered = log.append(transaction("transfers", "pay-4712")).orTimeout(20, TimeUnit.SECONDS).join();
                log.append(transaction("transfers", null)).orTimeout(20, TimeUnit.SECONDS).join();
                peers.snapshot("gw-1");
                log.append(transaction("transfers", null)).orTimeout(20, TimeUnit.SECONDS).join();
            }
        }
        try (InstanceGroupPeers peers = InstanceGroupPeers.alone(directory.resolve("group"))) {
            final BufferedWriteLogPositions positions = start(peers, 1).get("gw-1");
            assertThat(InstanceGroupPeers.await(() -> positions.lastPosition("rewind-bank", "transfers") == 3, WAIT))
                    .isTrue();
            try (ObjectStorageBufferedWriteLog log = log(storage, peers, "gw-1", positions)) {
                assertThat(log.append(transaction("transfers", "pay-4712")).orTimeout(20, TimeUnit.SECONDS).join())
                        .isEqualTo(new BufferAcceptance(answered.transactionId(), true, 3));
            }
            assertThat(positions.lastPosition("rewind-bank", "transfers")).isEqualTo(3);
            assertThat(storage.list("intake/gw-1/")).as("the resend's batch is stored, and the group logs nothing of it")
                    .hasSize(4);
        }
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void theRetentionRemovesAnAppliedBatchThroughTheGroupAndARestartedInstanceStillKnowsIt(
            @TempDir final Path directory) throws net.skycomposer.sgc.gateway.LeaderJobFailure {
        final FileSystemObjectStorage storage = new FileSystemObjectStorage(directory.resolve("bucket"));
        final java.time.Clock later = java.time.Clock.offset(java.time.Clock.systemUTC(), Duration.ofHours(2));
        final List<String> batches;
        try (InstanceGroupPeers peers = InstanceGroupPeers.alone(directory.resolve("group"))) {
            final BufferedWriteLogPositions positions = startWithRetention(peers);
            try (ObjectStorageBufferedWriteLog log = log(storage, peers, "gw-1", positions)) {
                log.append(transaction("transfers", null)).orTimeout(20, TimeUnit.SECONDS).join();
                log.append(transaction("transfers", null)).orTimeout(20, TimeUnit.SECONDS).join();
            }
            batches = storage.list("intake/gw-1/");
            assertThat(batches).hasSize(2);
            new ObjectStorageLoggedAsynchronousWrites(storage, positions, peers.sharedEntries("gw-1"),
                    java.time.Clock.systemUTC()).applied("rewind-bank", "transfers", 1);
            assertThat(InstanceGroupPeers.await(() -> !positions.releasedUpTo(Long.MAX_VALUE).isEmpty(), WAIT))
                    .isTrue();
            new WriteLogRetention(() -> storage, () -> peers.sharedEntries("gw-1"), positions, Duration.ofHours(1),
                    later, new io.micrometer.core.instrument.simple.SimpleMeterRegistry()).run();
            assertThat(storage.list("intake/gw-1/")).containsExactly(batches.get(1));
            assertThat(InstanceGroupPeers.await(() -> !positions.known(batches.getFirst()), WAIT)).isTrue();
            peers.snapshot("gw-1");
        }
        try (InstanceGroupPeers peers = InstanceGroupPeers.alone(directory.resolve("group"))) {
            final BufferedWriteLogPositions positions = startWithRetention(peers);
            assertThat(InstanceGroupPeers.await(() -> positions.known(batches.get(1)), WAIT)).isTrue();
            assertThat(positions.known(batches.getFirst())).isFalse();
            assertThat(positions.backlog("rewind-bank", "transfers")).isEqualTo(1);
            assertThat(positions.committedAfter("rewind-bank", "transfers", 0, 10))
                    .extracting(BufferedWriteLogPositions.Committed::position).containsExactly(2L);
        }
    }

    private static BufferedWriteLogPositions startWithRetention(final InstanceGroupPeers peers) {
        final AtomicReference<BufferedWriteLogPositions> current = new AtomicReference<>();
        peers.with(() -> {
            current.set(new BufferedWriteLogPositions());
            return InstanceGroupSharedEntries.applier(current.get());
        }).alsoWith(() -> List.of(
                InstanceGroupSharedEntries.applier(new BufferedWriteAppliedPositions(current.get())),
                InstanceGroupSharedEntries.applier(new WriteLogRetention(() -> null, () -> null, current.get(),
                        Duration.ofHours(1), java.time.Clock.systemUTC(),
                        new io.micrometer.core.instrument.simple.SimpleMeterRegistry()))));
        peers.start("gw-1");
        assertThat(peers.awaitLeader(WAIT)).isPresent();
        return current.get();
    }
}

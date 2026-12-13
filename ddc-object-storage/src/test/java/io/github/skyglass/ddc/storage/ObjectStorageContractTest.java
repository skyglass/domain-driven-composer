package io.github.skyglass.ddc.storage;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

import io.github.skyglass.ddc.storage.ObjectStorage.BucketState;
import io.github.skyglass.ddc.storage.ObjectStorage.CreateOutcome;

/**
 * The contract of the object storage port (ADR-155): the same cases run against every implementation, so the
 * filesystem, SeaweedFS, and Amazon S3 behave alike. Each test gets an empty storage of its own.
 */
abstract class ObjectStorageContractTest {
    private static final int RACES = 10;
    private ObjectStorage storage;

    /**
     * @param test the name of the test that needs the storage, for a storage of its own
     * @return an empty storage that only this test uses
     * @throws Exception if the storage cannot be created
     */
    protected abstract ObjectStorage emptyStorage(String test) throws Exception;

    @BeforeEach
    void createStorage(final TestInfo test) throws Exception {
        this.storage = emptyStorage(test.getTestMethod().orElseThrow().getName());
    }

    // [utest -> dsn~object-storage-behind-one-port~1]
    @Test
    void aCreatedObjectReadsBackTheSameBytes() {
        final byte[] content = { 0, 1, 2, (byte) 0xff, 'l', 'o', 'g' };
        assertThat(this.storage.create("chunk/1", content)).isEqualTo(CreateOutcome.CREATED);
        assertThat(this.storage.read("chunk/1")).hasValueSatisfying(bytes -> assertThat(bytes).isEqualTo(content));
    }

    @Test
    void aMissingObjectReadsEmpty() {
        assertThat(this.storage.read("chunk/missing")).isEmpty();
    }

    // [utest -> dsn~object-storage-behind-one-port~1]
    @Test
    void aListingByPrefixReturnsExactlyTheWrittenKeysInKeyOrder() {
        for (final String key : List.of("a/3", "a/1", "b/1", "a/2", "ab")) {
            this.storage.create(key, key.getBytes(UTF_8));
        }
        assertThat(this.storage.list("a/")).containsExactly("a/1", "a/2", "a/3");
        assertThat(this.storage.list("")).containsExactly("a/1", "a/2", "a/3", "ab", "b/1");
        assertThat(this.storage.list("c/")).isEmpty();
    }

    @Test
    void aDeleteRemovesTheObjectAndADeleteOfNothingChangesNothing() {
        this.storage.create("chunk/1", new byte[] { 1 });
        this.storage.create("chunk/2", new byte[] { 2 });
        this.storage.delete("chunk/1");
        this.storage.delete("chunk/never-written");
        assertThat(this.storage.read("chunk/1")).isEmpty();
        assertThat(this.storage.list("chunk/")).containsExactly("chunk/2");
    }

    // [utest -> dsn~object-storage-behind-one-port~1]
    @Test
    void aSecondCreateOfAKeyLosesAndKeepsTheFirstBytes() {
        this.storage.create("chunk/1", "first".getBytes(UTF_8));
        assertThat(this.storage.create("chunk/1", "second".getBytes(UTF_8))).isEqualTo(CreateOutcome.LOST_RACE);
        assertThat(this.storage.read("chunk/1")).hasValueSatisfying(
                bytes -> assertThat(new String(bytes, UTF_8)).isEqualTo("first"));
    }

    // [utest -> dsn~object-storage-behind-one-port~1]
    @Test
    void ofTwoConcurrentWritersExactlyOneWinsAndTheOtherLearnsThatItLost() throws Exception {
        try (ExecutorService writers = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < RACES; ++round) {
                final String key = "race/" + round;
                final CyclicBarrier start = new CyclicBarrier(2);
                final Future<CreateOutcome> first = writers.submit(() -> {
                    start.await();
                    return this.storage.create(key, "first".getBytes(UTF_8));
                });
                final Future<CreateOutcome> second = writers.submit(() -> {
                    start.await();
                    return this.storage.create(key, "second".getBytes(UTF_8));
                });
                final List<CreateOutcome> outcomes = List.of(first.get(), second.get());
                final String winner = outcomes.get(0) == CreateOutcome.CREATED ? "first" : "second";
                assertThat(outcomes).as(key).containsExactlyInAnyOrder(CreateOutcome.CREATED, CreateOutcome.LOST_RACE);
                assertThat(this.storage.read(key)).hasValueSatisfying(
                        bytes -> assertThat(new String(bytes, UTF_8)).as(key).isEqualTo(winner));
            }
        }
    }

    @Test
    void theBucketOfAWorkingStorageIsReady() {
        assertThat(this.storage.checkBucket().state()).isEqualTo(BucketState.READY);
    }
}

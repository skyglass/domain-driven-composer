package io.github.skyglass.ddc.storage;

import static io.github.skyglass.ddc.storage.S3ObjectStorageTest.assertUnavailable;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.skyglass.ddc.storage.FakeS3Endpoint.Answer;
import io.github.skyglass.ddc.storage.ObjectStorage.BucketCheck;
import io.github.skyglass.ddc.storage.ObjectStorage.BucketState;
import io.github.skyglass.ddc.storage.ObjectStorage.CreateOutcome;

/**
 * How the S3 implementation turns each answer of a store into the port's outcome: a fake endpoint answers with the
 * status and body a store sends, so every branch runs over real HTTP without SeaweedFS and without mocking the SDK.
 */
class S3ObjectStorageAnswersTest {
    private static final Duration TIMEOUT = Duration.ofSeconds(2);
    private FakeS3Endpoint endpoint;
    private S3ObjectStorage storage;
    private S3StorageSettings settings;

    @BeforeEach
    void start() throws Exception {
        this.endpoint = new FakeS3Endpoint();
        this.settings = new S3StorageSettings(this.endpoint.uri(), "bucket", "us-east-1", () -> "id", () -> "secret",
                TIMEOUT, TIMEOUT);
        this.storage = new S3ObjectStorage(this.settings, 2, Duration.ofMillis(1));
    }

    @AfterEach
    void stop() {
        this.storage.close();
        this.endpoint.close();
    }

    @Test
    void createsAnObjectOnlyIfItIsAbsent() {
        this.endpoint.answerAlways(Answer.ok(""));
        assertThat(this.storage.create("chunk/1", "first".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo(CreateOutcome.CREATED);
        assertThat(this.endpoint.requests()).containsExactly("PUT /bucket/chunk/1");
    }

    // [utest -> dsn~object-storage-behind-one-port~1]
    @Test
    void reportsALostRaceOnlyWhenTheKeyExists() {
        this.endpoint.answerAlways(Answer.error(412, "PreconditionFailed"));
        assertThat(this.storage.create("chunk/1", new byte[1])).isEqualTo(CreateOutcome.LOST_RACE);
        assertThat(this.endpoint.requests()).hasSize(1);
    }

    @Test
    void retriesAConflictAndCreatesTheObject() {
        answerConflictsThen(1, Answer.ok(""));
        assertThat(this.storage.create("chunk/1", new byte[1])).isEqualTo(CreateOutcome.CREATED);
        assertThat(this.endpoint.requests()).hasSize(2);
    }

    @Test
    void retriesAConflictAndThenLosesTheRace() {
        answerConflictsThen(2, Answer.error(412, "PreconditionFailed"));
        assertThat(this.storage.create("chunk/1", new byte[1])).isEqualTo(CreateOutcome.LOST_RACE);
        assertThat(this.endpoint.requests()).hasSize(3);
    }

    // [utest -> dsn~object-storage-behind-one-port~1]
    @Test
    void reportsAConflictThatPersistsAsUnavailableNeverAsALostRace() {
        this.endpoint.answerAlways(Answer.error(409, "ConditionalRequestConflict"));
        assertUnavailable(BucketState.UNREACHABLE, () -> this.storage.create("chunk/1", new byte[1]));
        assertThat(this.endpoint.requests()).hasSize(3);
    }

    @Test
    void reportsARetryInterruptedWhileWaitingAsUnavailableAndKeepsTheInterrupt() throws Exception {
        this.endpoint.answerAlways(Answer.error(409, "ConditionalRequestConflict"));
        try (S3ObjectStorage waiting = new S3ObjectStorage(this.settings, 2, Duration.ofMinutes(1))) {
            final CompletableFuture<Throwable> failure = new CompletableFuture<>();
            final Thread writer = Thread.ofPlatform().start(() -> {
                try {
                    waiting.create("chunk/1", new byte[1]);
                    failure.complete(null);
                } catch (final ObjectStorageUnavailableException exception) {
                    failure.complete(Thread.currentThread().isInterrupted() ? exception
                            : new AssertionError("the interrupt is lost", exception));
                }
            });
            // Sleeping before the retry, not reading the answer: an interrupt there aborts the request in the SDK.
            final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (writer.getState() != Thread.State.TIMED_WAITING && System.nanoTime() < deadline) {
                Thread.onSpinWait();
            }
            writer.interrupt();
            assertThat(failure.get(10, TimeUnit.SECONDS)).isInstanceOf(ObjectStorageUnavailableException.class)
                    .hasMessageStartingWith("E-OBJ-6");
        }
    }

    // Amazon S3 answers 409 ConditionalRequestConflict while a conflicting operation on the key finishes, and
    // documents a retry for it: the first answers are conflicts, the next the given one.
    private void answerConflictsThen(final int conflicts, final Answer then) {
        final AtomicInteger requests = new AtomicInteger();
        this.endpoint.answer(exchange -> requests.incrementAndGet() <= conflicts
                ? Answer.error(409, "ConditionalRequestConflict")
                : then);
    }

    // [utest -> dsn~object-storage-behind-one-port~1]
    @Test
    void reportsRefusedCredentialsWithTheirMitigation() {
        this.endpoint.answerAlways(Answer.error(403, "AccessDenied"));
        assertUnavailable(BucketState.CREDENTIALS_REFUSED, () -> this.storage.create("chunk/1", new byte[1]));
    }

    @Test
    void readsTheBytesOfAnObject() {
        this.endpoint.answerAlways(Answer.ok("first"));
        assertThat(this.storage.read("chunk/1")).hasValueSatisfying(
                bytes -> assertThat(new String(bytes, StandardCharsets.UTF_8)).isEqualTo("first"));
    }

    @Test
    void readsAMissingObjectAsEmpty() {
        this.endpoint.answerAlways(Answer.error(404, "NoSuchKey"));
        assertThat(this.storage.read("chunk/1")).isEmpty();
    }

    // [utest -> dsn~object-storage-behind-one-port~1]
    @Test
    void reportsAMissingBucketWithItsMitigation() {
        this.endpoint.answerAlways(Answer.error(404, "NoSuchBucket"));
        assertUnavailable(BucketState.BUCKET_MISSING, () -> this.storage.read("chunk/1"));
    }

    // [utest -> dsn~object-storage-behind-one-port~1]
    @Test
    void listsEveryPageInKeyOrderWithoutKeyCount() {
        this.endpoint.answer(exchange -> exchange.getRequestURI().getRawQuery().contains("continuation-token")
                ? Answer.listing(false, null, "chunk/3")
                : Answer.listing(true, "next", "chunk/2", "chunk/1"));
        assertThat(this.storage.list("chunk/")).containsExactly("chunk/1", "chunk/2", "chunk/3");
        assertThat(this.endpoint.requests()).hasSize(2);
        assertThat(this.endpoint.requests().get(0)).contains("max-keys=2");
    }

    @Test
    void deletesAnObject() {
        this.endpoint.answerAlways(new Answer(204, ""));
        this.storage.delete("chunk/1");
        assertThat(this.endpoint.requests()).containsExactly("DELETE /bucket/chunk/1");
    }

    @ParameterizedTest(name = "{0} is {1}")
    @CsvSource({ "200, READY", "404, BUCKET_MISSING", "403, CREDENTIALS_REFUSED", "401, CREDENTIALS_REFUSED",
            "400, UNREACHABLE" })
    void checksTheBucketWithHeadBucket(final int status, final BucketState expected) {
        this.endpoint.answerAlways(new Answer(status, ""));
        final BucketCheck check = this.storage.checkBucket();
        assertThat(check.state()).as(check.detail()).isEqualTo(expected);
        assertThat(this.endpoint.requests()).containsExactly("HEAD /bucket");
        assertThat(check.detail()).startsWith("bucket bucket");
    }
}

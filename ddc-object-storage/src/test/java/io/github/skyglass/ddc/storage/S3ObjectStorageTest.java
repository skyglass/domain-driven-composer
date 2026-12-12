package io.github.skyglass.ddc.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.storage.ObjectStorage.BucketCheck;
import io.github.skyglass.ddc.storage.ObjectStorage.BucketState;

/** The S3 implementation without a store: an endpoint that never answers, a closed port, and settings it refuses. */
class S3ObjectStorageTest {
    private static final Duration TIMEOUT = Duration.ofSeconds(1);
    private static final Supplier<String> ID = () -> "id";
    private static final Supplier<String> SECRET = () -> "secret";

    @Test
    void anEndpointThatNeverAnswersIsUnreachableWithinTheTimeouts() throws IOException {
        try (ServerSocket silent = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
                S3ObjectStorage storage = new S3ObjectStorage(settings(local(silent.getLocalPort())))) {
            final long start = System.nanoTime();
            final BucketCheck check = storage.checkBucket();
            final Duration took = Duration.ofNanos(System.nanoTime() - start);
            assertThat(check.state()).as(check.detail()).isEqualTo(BucketState.UNREACHABLE);
            assertThat(check.detail()).startsWith("bucket bucket: ");
            assertThat(took).isLessThan(TIMEOUT.multipliedBy(3));
        }
    }

    @Test
    void everyCallToAClosedPortIsUnreachable() throws IOException {
        final int port;
        try (ServerSocket free = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            port = free.getLocalPort();
        }
        try (S3ObjectStorage storage = new S3ObjectStorage(settings(local(port)))) {
            assertUnavailable(BucketState.UNREACHABLE, () -> storage.create("k", new byte[1]));
            assertUnavailable(BucketState.UNREACHABLE, () -> storage.read("k"));
            assertUnavailable(BucketState.UNREACHABLE, () -> storage.list(""));
            assertUnavailable(BucketState.UNREACHABLE, () -> storage.delete("k"));
            assertThat(storage.checkBucket().state()).isEqualTo(BucketState.UNREACHABLE);
        }
    }

    // [utest -> dsn~object-storage-behind-one-port~1]
    @Test
    void asksForTheCredentialsAtEveryCallSoThatARotatedSecretApplies() throws Exception {
        final AtomicInteger asked = new AtomicInteger();
        try (FakeS3Endpoint endpoint = new FakeS3Endpoint();
                S3ObjectStorage storage = new S3ObjectStorage(new S3StorageSettings(endpoint.uri(), "bucket",
                        "us-east-1", () -> "id-" + asked.incrementAndGet(), SECRET, TIMEOUT, TIMEOUT))) {
            storage.checkBucket();
            storage.checkBucket();
            assertThat(asked.get()).isGreaterThanOrEqualTo(2);
        }
    }

    @Test
    void refusesSettingsWithoutABucket() {
        final URI endpoint = local(1);
        assertThatThrownBy(() -> new S3StorageSettings(endpoint, " ", "us-east-1", ID, SECRET, TIMEOUT, TIMEOUT))
                .isInstanceOf(IllegalArgumentException.class).hasMessageStartingWith("E-OBJ-3")
                .hasMessageContaining("'bucket'");
    }

    @Test
    void refusesATimeoutThatIsNotPositive() {
        final URI endpoint = local(1);
        assertThatThrownBy(
                () -> new S3StorageSettings(endpoint, "bucket", "us-east-1", ID, SECRET, TIMEOUT, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class).hasMessageStartingWith("E-OBJ-4")
                .hasMessageContaining("'request-timeout'");
    }

    @Test
    void showsNoCredentialInTheSettingsText() {
        final S3StorageSettings settings = new S3StorageSettings(local(1), "bucket", "us-east-1", ID,
                () -> "do-not-show", TIMEOUT, TIMEOUT);
        assertThat(settings.toString()).contains("bucket=bucket").doesNotContain("do-not-show").doesNotContain("Lambda");
    }

    private static S3StorageSettings settings(final URI endpoint) {
        return new S3StorageSettings(endpoint, "bucket", "us-east-1", ID, SECRET, TIMEOUT, TIMEOUT);
    }

    static URI local(final int port) {
        return URI.create("http://127.0.0.1:" + port);
    }

    static void assertUnavailable(final BucketState reason, final ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ObjectStorageUnavailableException.class,
                exception -> assertThat(exception.reason()).as(exception.getMessage()).isEqualTo(reason))
                .hasMessageStartingWith("E-OBJ-5").hasMessageContaining(switch (reason) {
                    case CREDENTIALS_REFUSED -> "Check the access key ID and the secret access key";
                    case BUCKET_MISSING -> "Create the bucket";
                    default -> "Check that the endpoint is reachable";
                });
    }
}

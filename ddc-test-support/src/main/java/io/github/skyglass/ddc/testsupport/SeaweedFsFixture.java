package io.github.skyglass.ddc.testsupport;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.profiles.ProfileFile;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;

/**
 * The one SeaweedFS container that the integration tests of a build share, the local S3-compatible object storage of
 * ADR-155, started on first use under a lock of the machine and reused between runs like {@link SharedTestDatabase}
 * (ADR-35). It has one identity, which may create buckets; every test class creates a bucket of its own, named by the
 * test and the run. The image is pinned by its digest, so a new image that breaks the conditional create fails the
 * contract test instead of a run.
 */
public final class SeaweedFsFixture {

    /** SeaweedFS 4.57, the image that {@code config/seaweedfs/compose.yml} pins too. */
    public static final String IMAGE =
            "chrislusf/seaweedfs@sha256:ac75168c58bd25cb9a01ae7e41647373c53a20894ed5696f3aa2d17f12a29e6f";

    /** The test identity's access key ID; a test-only credential of a container on this machine. */
    public static final String ACCESS_KEY_ID = "ddc-test";

    /** The test identity's secret access key; a test-only credential of a container on this machine. */
    public static final String SECRET_ACCESS_KEY = "ddc-test-only";

    /** The region the tests sign with; SeaweedFS accepts any. */
    public static final String REGION = "us-east-1";

    private static final int S3_PORT = 8333;
    private static final String RUN = HexFormat.of().toHexDigits(ThreadLocalRandom.current().nextInt());
    private static final Duration STARTUP = Duration.ofMinutes(2);
    private static final Duration RETRY_PAUSE = Duration.ofMillis(200);
    /** No AWS profile file of the machine applies to the tests. */
    private static final ProfileFile NO_PROFILES = ProfileFile.builder()
            .content(new ByteArrayInputStream(new byte[0])).type(ProfileFile.Type.CONFIGURATION).build();

    private SeaweedFsFixture() {
    }

    /** @return the S3 endpoint of the shared container, started on first use */
    public static URI endpoint() {
        final GenericContainer<?> container = Holder.CONTAINER;
        return URI.create("http://" + container.getHost() + ":" + container.getMappedPort(S3_PORT));
    }

    /**
     * Creates a new, empty bucket for one test of this run.
     *
     * @param test what the bucket is for, for example the test class's name
     * @return the bucket's name
     */
    public static String createBucket(final String test) {
        final String name = bucketName(test);
        try (S3Client admin = S3Client.builder().endpointOverride(endpoint()).region(Region.of(REGION))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true)
                        .profileFile(NO_PROFILES).build())
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .overrideConfiguration(ClientOverrideConfiguration.builder()
                        .defaultProfileFileSupplier(() -> NO_PROFILES).defaultProfileFile(NO_PROFILES).build())
                .credentialsProvider(
                        StaticCredentialsProvider.create(AwsBasicCredentials.create(ACCESS_KEY_ID, SECRET_ACCESS_KEY)))
                .build()) {
            createRetrying(admin, name);
            return name;
        }
    }

    // The S3 port listens before the filer behind it is ready: retry until the bucket exists.
    private static void createRetrying(final S3Client admin, final String name) {
        final Instant deadline = Instant.now().plus(STARTUP);
        while (true) {
            try {
                admin.createBucket(request -> request.bucket(name));
                return;
            } catch (final BucketAlreadyOwnedByYouException _) {
                return; // created by an earlier attempt whose answer was lost
            } catch (final SdkException exception) {
                if (Instant.now().isAfter(deadline)) {
                    throw new IllegalStateException("SeaweedFS did not create the bucket " + name + ".", exception);
                }
                pause();
            }
        }
    }

    private static void pause() {
        try {
            Thread.sleep(RETRY_PAUSE);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for SeaweedFS.", exception);
        }
    }

    /**
     * @param test what the bucket is for
     * @return a bucket name of at most 63 lower-case letters, digits, and hyphens, unique per test and run
     */
    static String bucketName(final String test) {
        final String cleaned = test.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-)|(-$)", "");
        final String trimmed = cleaned.length() > 50 ? cleaned.substring(0, 50) : cleaned;
        return "t-" + trimmed + "-" + RUN;
    }

    private static final class Holder {
        private static final GenericContainer<?> CONTAINER = start();

        /**
         * Starts or reuses the container and never closes it, like the shared database (ADR-35); the
         * manage-test-docker skill removes it. Its usage report is off (constr~no-internal-telemetry~1).
         *
         * @return the started container
         */
        @SuppressWarnings({ "java:S2095", "resource" })
        private static GenericContainer<?> start() {
            final GenericContainer<?> container = new GenericContainer<>(DockerImageName.parse(IMAGE)
                    .asCompatibleSubstituteFor("chrislusf/seaweedfs"))
                    .withEnv("AWS_ACCESS_KEY_ID", ACCESS_KEY_ID)
                    .withEnv("AWS_SECRET_ACCESS_KEY", SECRET_ACCESS_KEY)
                    .withCommand("server", "-s3", "-dir=/data", "-master.volumeSizeLimitMB=64",
                            "-master.telemetry=false")
                    .withLabel("io.github.skyglass.ddc.shared-test-seaweedfs", "true")
                    .withExposedPorts(S3_PORT)
                    .waitingFor(Wait.forListeningPorts(S3_PORT).withStartupTimeout(STARTUP))
                    .withReuse(true);
            BuildLock.whileHolding(Path.of(System.getProperty("java.io.tmpdir"), "ddc-shared-test-seaweedfs.lock"),
                    container::start);
            return container;
        }
    }
}

package io.github.skyglass.ddc.storage;

import java.net.URI;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * The contract of the object storage against Amazon S3, run by hand in the AWS run only (developer guide, "Object
 * storage"): it needs a bucket in {@code DDC_TEST_S3_BUCKET}, its region in {@code DDC_TEST_S3_REGION}, and the
 * credentials in {@code AWS_ACCESS_KEY_ID} and {@code AWS_SECRET_ACCESS_KEY}, never on a command line. Each test works
 * under a key prefix of its own and deletes its objects afterwards.
 */
@EnabledIfEnvironmentVariable(named = "DDC_TEST_S3_BUCKET", matches = ".+")
class AmazonS3ObjectStorageContractIT extends ObjectStorageContractTest {
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final String RUN = HexFormat.of().toHexDigits(ThreadLocalRandom.current().nextInt());
    private S3ObjectStorage storage;
    private PrefixedObjectStorage prefixed;

    // [itest -> dsn~object-storage-behind-one-port~1]
    @Override
    protected ObjectStorage emptyStorage(final String test) {
        final String region = System.getenv("DDC_TEST_S3_REGION");
        this.storage = new S3ObjectStorage(new S3StorageSettings(
                URI.create("https://s3." + region + ".amazonaws.com"), System.getenv("DDC_TEST_S3_BUCKET"), region,
                () -> System.getenv("AWS_ACCESS_KEY_ID"), () -> System.getenv("AWS_SECRET_ACCESS_KEY"), TIMEOUT,
                TIMEOUT), 2, Duration.ofMillis(100));
        this.prefixed = new PrefixedObjectStorage(this.storage, "ddc-contract-test/" + RUN + "/" + test + "/");
        return this.prefixed;
    }

    @AfterEach
    void deleteTheObjectsAndClose() {
        this.prefixed.list("").forEach(this.prefixed::delete);
        this.storage.close();
    }

    /** The storage under one key prefix, so that tests share a bucket and each still sees an empty one. */
    private record PrefixedObjectStorage(ObjectStorage storage, String prefix) implements ObjectStorage {
        @Override
        public CreateOutcome create(final String key, final byte[] content) {
            return this.storage.create(this.prefix + key, content);
        }

        @Override
        public Optional<byte[]> read(final String key) {
            return this.storage.read(this.prefix + key);
        }

        @Override
        public List<String> list(final String keyPrefix) {
            return this.storage.list(this.prefix + keyPrefix).stream()
                    .map(key -> key.substring(this.prefix.length())).toList();
        }

        @Override
        public void delete(final String key) {
            this.storage.delete(this.prefix + key);
        }

        @Override
        public BucketCheck checkBucket() {
            return this.storage.checkBucket();
        }
    }
}

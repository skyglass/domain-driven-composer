package io.github.skyglass.ddc.storage;

import java.time.Duration;

import org.junit.jupiter.api.AfterEach;

import io.github.skyglass.ddc.testsupport.SeaweedFsFixture;

/**
 * The contract of the object storage against SeaweedFS in the container the build shares, each test in a bucket of
 * its own. Listings read two keys a page, so every listing of the contract follows the continuation token. The same
 * class runs against Amazon S3 in the AWS run (developer guide, "Object storage").
 */
class S3ObjectStorageContractIT extends ObjectStorageContractTest {
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private S3ObjectStorage storage;

    // [itest -> dsn~object-storage-behind-one-port~1]
    @Override
    protected ObjectStorage emptyStorage(final String test) {
        final String bucket = SeaweedFsFixture.createBucket(test);
        this.storage = new S3ObjectStorage(new S3StorageSettings(SeaweedFsFixture.endpoint(), bucket,
                SeaweedFsFixture.REGION, () -> SeaweedFsFixture.ACCESS_KEY_ID,
                () -> SeaweedFsFixture.SECRET_ACCESS_KEY, TIMEOUT, TIMEOUT), 2, Duration.ofMillis(100));
        return this.storage;
    }

    @AfterEach
    void close() {
        this.storage.close();
    }
}

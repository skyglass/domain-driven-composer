package io.github.skyglass.ddc.storage;

import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import io.github.skyglass.ddc.errors.ErrorMessage;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.profiles.ProfileFile;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;

/**
 * The object storage in a bucket of an S3-compatible store, SeaweedFS or Amazon S3 (ADR-155), through the synchronous
 * client of the AWS SDK for Java over the JDK's URL connection, with path-style access. A create sends
 * {@code If-None-Match: *}, so the store lets exactly one of two writers of a key win. Every SDK failure becomes an
 * outcome or the exception of the port.
 */
public final class S3ObjectStorage implements ObjectStorage, AutoCloseable {
    private static final int PRECONDITION_FAILED = 412;
    private static final int CONFLICT = 409;
    private static final int NOT_FOUND = 404;
    private static final int FORBIDDEN = 403;
    private static final int UNAUTHORIZED = 401;
    private static final int PAGE_SIZE = 1000;
    private static final int CONFLICT_ATTEMPTS = 3;
    private static final Duration CONFLICT_PAUSE = Duration.ofMillis(100);
    /** The settings decide everything: no AWS profile file of the host applies. */
    private static final ProfileFile NO_PROFILES = ProfileFile.builder()
            .content(new ByteArrayInputStream(new byte[0])).type(ProfileFile.Type.CONFIGURATION).build();
    private final S3Client client;
    private final String bucket;
    private final int pageSize;
    private final Duration conflictPause;

    /** @param settings where the storage is, its credentials, and its timeouts */
    public S3ObjectStorage(final S3StorageSettings settings) {
        this(settings, PAGE_SIZE, CONFLICT_PAUSE);
    }

    /**
     * @param settings      where the storage is, its credentials, and its timeouts
     * @param pageSize      how many keys one listing call returns at most
     * @param conflictPause the pause before the first retry of a conflicting create, longer for each further one
     */
    S3ObjectStorage(final S3StorageSettings settings, final int pageSize, final Duration conflictPause) {
        Objects.requireNonNull(settings, "settings must not be null");
        this.bucket = settings.bucket();
        this.pageSize = pageSize;
        this.conflictPause = Objects.requireNonNull(conflictPause, "conflictPause must not be null");
        this.client = S3Client.builder().endpointOverride(settings.endpoint()).region(Region.of(settings.region()))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true)
                        .profileFile(NO_PROFILES).build())
                .credentialsProvider(() -> AwsBasicCredentials.create(settings.accessKeyId().get(),
                        settings.secretAccessKey().get()))
                .httpClientBuilder(UrlConnectionHttpClient.builder().connectionTimeout(settings.connectTimeout())
                        .socketTimeout(settings.requestTimeout()))
                .overrideConfiguration(ClientOverrideConfiguration.builder().apiCallTimeout(settings.requestTimeout())
                        .apiCallAttemptTimeout(settings.requestTimeout())
                        .defaultProfileFileSupplier(() -> NO_PROFILES).defaultProfileFile(NO_PROFILES).build())
                .build();
    }

    /**
     * Creates the object if its key is absent. Only {@code 412 Precondition Failed} means another writer created the
     * key first. Amazon S3 answers {@code 409 ConditionalRequestConflict} when a conflicting operation on the key, such
     * as a delete, finished during the upload, and documents a retry for it; a conflict that persists after
     * {@value #CONFLICT_ATTEMPTS} attempts makes the storage unavailable, never a lost race, because no writer may have
     * won.
     */
    // [impl -> dsn~object-storage-behind-one-port~1]
    @Override
    public CreateOutcome create(final String key, final byte[] content) {
        Objects.requireNonNull(content, "content must not be null");
        for (int attempt = 1;; attempt++) {
            try {
                this.client.putObject(
                        PutObjectRequest.builder().bucket(this.bucket).key(key).ifNoneMatch("*").build(),
                        RequestBody.fromBytes(content));
                return CreateOutcome.CREATED;
            } catch (final S3Exception exception) {
                if (exception.statusCode() == PRECONDITION_FAILED) {
                    return CreateOutcome.LOST_RACE;
                }
                if (exception.statusCode() != CONFLICT || attempt == CONFLICT_ATTEMPTS) {
                    throw unavailable("create", key, exception);
                }
                pauseBeforeRetry(attempt);
            } catch (final SdkException exception) {
                throw unavailable("create", key, exception);
            }
        }
    }

    private void pauseBeforeRetry(final int attempt) {
        try {
            Thread.sleep(this.conflictPause.multipliedBy(attempt));
        } catch (final InterruptedException _) {
            Thread.currentThread().interrupt();
            throw new ObjectStorageUnavailableException(BucketState.UNREACHABLE, ErrorMessage.error("E-OBJ-6")
                    .message("The object storage's create in bucket {{bucket}} was interrupted.", this.bucket)
                    .mitigation("Read the key to learn whether the object exists, then retry the write.")
                    .toString());
        }
    }

    @Override
    public Optional<byte[]> read(final String key) {
        try {
            return Optional.of(this.client
                    .getObjectAsBytes(GetObjectRequest.builder().bucket(this.bucket).key(key).build()).asByteArray());
        } catch (final S3Exception exception) {
            if (exception.statusCode() == NOT_FOUND && !isMissingBucket(exception)) {
                return Optional.empty();
            }
            throw unavailable("read", key, exception);
        } catch (final SdkException exception) {
            throw unavailable("read", key, exception);
        }
    }

    @Override
    public List<String> list(final String prefix) {
        Objects.requireNonNull(prefix, "prefix must not be null");
        try {
            // The paginator follows the continuation token; it never relies on KeyCount, which SeaweedFS omits.
            return this.client
                    .listObjectsV2Paginator(ListObjectsV2Request.builder().bucket(this.bucket).prefix(prefix)
                            .maxKeys(this.pageSize).build())
                    .contents().stream().map(S3Object::key).sorted().toList();
        } catch (final SdkException exception) {
            throw unavailable("list", prefix, exception);
        }
    }

    @Override
    public void delete(final String key) {
        try {
            this.client.deleteObject(DeleteObjectRequest.builder().bucket(this.bucket).key(key).build());
        } catch (final SdkException exception) {
            throw unavailable("delete", key, exception);
        }
    }

    @Override
    public BucketCheck checkBucket() {
        try {
            this.client.headBucket(HeadBucketRequest.builder().bucket(this.bucket).build());
            return new BucketCheck(BucketState.READY, "bucket " + this.bucket);
        } catch (final SdkException exception) {
            return new BucketCheck(state(exception), "bucket " + this.bucket + ": " + exception.getMessage());
        }
    }

    @Override
    public void close() {
        this.client.close();
    }

    private static boolean isMissingBucket(final S3Exception exception) {
        return exception.awsErrorDetails() != null && "NoSuchBucket".equals(exception.awsErrorDetails().errorCode());
    }

    static BucketState state(final SdkException exception) {
        if (exception instanceof final S3Exception answer) {
            return switch (answer.statusCode()) {
                case FORBIDDEN, UNAUTHORIZED -> BucketState.CREDENTIALS_REFUSED;
                case NOT_FOUND -> BucketState.BUCKET_MISSING;
                default -> BucketState.UNREACHABLE;
            };
        }
        return BucketState.UNREACHABLE;
    }

    private ObjectStorageUnavailableException unavailable(final String call, final String key,
            final SdkException exception) {
        final BucketState state = state(exception);
        return new ObjectStorageUnavailableException(state, ErrorMessage.error("E-OBJ-5")
                .message("The object storage failed to {{call|uq}} {{key}} in bucket {{bucket}} ({{state|uq}}): "
                        + "{{cause}}", call, key, this.bucket, state, exception.getMessage())
                .mitigation(mitigation(state)).toString());
    }

    private static String mitigation(final BucketState state) {
        return switch (state) {
            case CREDENTIALS_REFUSED -> "Check the access key ID and the secret access key, and that the bucket's "
                    + "policy grants them this call.";
            case BUCKET_MISSING -> "Create the bucket, or correct the bucket's name.";
            default -> "Check that the endpoint is reachable from the gateway; the call may be retried.";
        };
    }
}

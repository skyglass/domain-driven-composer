package io.github.skyglass.ddc.storage;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import java.util.function.Supplier;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * Where an S3-compatible object storage is, how to log in, and how long a call may take (ADR-155). The credentials are
 * suppliers, asked when a call signs its request, so a rotated secret applies at the next call; the gateway backs them
 * with secret references, never plain text.
 *
 * @param endpoint        the storage's URL, for example {@code http://seaweedfs:8333}
 * @param bucket          the bucket, which the operator creates
 * @param region          the signing region; S3-compatible stores accept any, Amazon S3 needs the bucket's
 * @param accessKeyId     the access key ID, asked at each call
 * @param secretAccessKey the secret access key, asked at each call
 * @param connectTimeout  how long opening a connection may take
 * @param requestTimeout  how long a whole call may take, retries included
 */
public record S3StorageSettings(URI endpoint, String bucket, String region, Supplier<String> accessKeyId,
        Supplier<String> secretAccessKey, Duration connectTimeout, Duration requestTimeout) {
    /** Checks the settings. */
    public S3StorageSettings {
        Objects.requireNonNull(endpoint, "endpoint must not be null");
        Objects.requireNonNull(accessKeyId, "accessKeyId must not be null");
        Objects.requireNonNull(secretAccessKey, "secretAccessKey must not be null");
        requireText(bucket, "bucket");
        requireText(region, "region");
        requirePositive(connectTimeout, "connect-timeout");
        requirePositive(requestTimeout, "request-timeout");
    }

    /** @return the settings without the credentials, which a record's own text would show */
    @Override
    public String toString() {
        return "S3StorageSettings[endpoint=" + this.endpoint + ", bucket=" + this.bucket + ", region=" + this.region
                + ", connectTimeout=" + this.connectTimeout + ", requestTimeout=" + this.requestTimeout + "]";
    }

    private static void requireText(final String value, final String setting) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(ErrorMessage.error("E-OBJ-3")
                    .message("The object storage setting {{setting}} is missing.", setting)
                    .mitigation("Set it together with the object storage's endpoint.").toString());
        }
    }

    private static void requirePositive(final Duration value, final String setting) {
        if (value == null || value.isNegative() || value.isZero()) {
            throw new IllegalArgumentException(ErrorMessage.error("E-OBJ-4")
                    .message("The object storage setting {{setting}} must be positive, but is {{value}}.", setting,
                            String.valueOf(value))
                    .mitigation("Set a duration above zero, for example 10s.").toString());
        }
    }
}

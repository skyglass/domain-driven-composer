package io.github.skyglass.ddc.storage;

import java.util.Objects;

import io.github.skyglass.ddc.storage.ObjectStorage.BucketState;

/**
 * The storage could not carry out a call: it cannot be reached, it refuses the credentials, or the bucket is missing.
 * Its message starts with an error code and names a mitigation (ADR-48).
 */
public final class ObjectStorageUnavailableException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    /** Why the call failed; serializable, as an enum constant. */
    private final BucketState reason;

    /**
     * @param reason  why the call failed
     * @param message the message, built with an error code
     */
    public ObjectStorageUnavailableException(final BucketState reason, final String message) {
        super(message);
        this.reason = Objects.requireNonNull(reason, "reason must not be null");
    }

    /** @return why the call failed */
    public BucketState reason() {
        return this.reason;
    }
}

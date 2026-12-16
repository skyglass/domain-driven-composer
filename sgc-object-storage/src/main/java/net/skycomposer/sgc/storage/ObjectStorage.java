package net.skycomposer.sgc.storage;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One bucket of objects named by keys (ADR-155). An object is written only by a conditional create, so of two writers
 * of the same key exactly one wins, and a created object never changes. Every implementation passes the same contract
 * test; each turns every failure of its technology into an outcome of this port or an
 * {@link ObjectStorageUnavailableException}.
 *
 * <p>A create whose answer is lost may have stored the object: the caller reads the key to learn whether its own bytes
 * are there. A read and a delete are safe to repeat.
 */
public interface ObjectStorage {
    /**
     * Writes an object only if no object has the key yet.
     *
     * @param key     the object's key
     * @param content the object's bytes
     * @return {@link CreateOutcome#CREATED} for the writer that won, {@link CreateOutcome#LOST_RACE} when the key held
     *         an object already, whose bytes stay unchanged
     * @throws ObjectStorageUnavailableException if the storage cannot be reached, refuses the credentials, or has no
     *                                           such bucket
     */
    CreateOutcome create(String key, byte[] content);

    /**
     * @param key the object's key
     * @return the object's bytes, or empty when no object has the key
     * @throws ObjectStorageUnavailableException if the storage cannot be reached, refuses the credentials, or has no
     *                                           such bucket
     */
    Optional<byte[]> read(String key);

    /**
     * @param prefix the start of the keys to list, empty for all
     * @return every key that starts with the prefix, in ascending order, read page by page
     * @throws ObjectStorageUnavailableException if the storage cannot be reached, refuses the credentials, or has no
     *                                           such bucket
     */
    List<String> list(String prefix);

    /**
     * Deletes an object; deleting a key without an object changes nothing.
     *
     * @param key the object's key
     * @throws ObjectStorageUnavailableException if the storage cannot be reached, refuses the credentials, or has no
     *                                           such bucket
     */
    void delete(String key);

    /**
     * Checks the bucket with one call on the bucket alone, within the configured timeouts.
     *
     * @return whether the bucket can be used, and why not
     */
    BucketCheck checkBucket();

    /** The outcome of a conditional create. */
    enum CreateOutcome {
        /** This writer created the object. */
        CREATED,
        /** Another writer created the object first; this writer's bytes were not stored. */
        LOST_RACE
    }

    /** Whether the bucket can be used, or why not. */
    enum BucketState {
        /** The storage answered, and the bucket can be used. */
        READY,
        /** The storage did not answer within the timeouts, refused the connection, or failed otherwise. */
        UNREACHABLE,
        /** The storage refused the credentials. */
        CREDENTIALS_REFUSED,
        /** The storage answered, but has no such bucket. */
        BUCKET_MISSING,
        /** The prefix in the bucket belongs to another installation of the gateway. */
        CLAIMED_BY_ANOTHER_INSTALLATION
    }

    /**
     * The result of a bucket check.
     *
     * @param state  whether the bucket can be used, or why not
     * @param detail what the storage answered, for an operator; never a credential
     */
    record BucketCheck(BucketState state, String detail) {
        /**
         * @param state  whether the bucket can be used, or why not
         * @param detail what the storage answered
         */
        public BucketCheck {
            Objects.requireNonNull(state, "state must not be null");
            Objects.requireNonNull(detail, "detail must not be null");
        }
    }
}

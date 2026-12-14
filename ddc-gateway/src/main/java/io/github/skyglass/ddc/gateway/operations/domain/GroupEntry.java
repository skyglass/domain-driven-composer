package io.github.skyglass.ddc.gateway.operations.domain;

import java.util.Arrays;
import java.util.Objects;

import org.jmolecules.ddd.annotation.ValueObject;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * A proposal to the instance group ({@code dom~group-entry~1}, ADR-196): metadata only, such as an object's key and positions, never the data it
 * refers to, which stays in object storage; so it holds at most {@link #MAX_METADATA_BYTES} bytes.
 *
 * @param kind           which applier applies it, such as {@code stream-versions}
 * @param idempotencyKey the key that makes a resent proposal take effect once
 * @param metadata       the metadata, at most {@link #MAX_METADATA_BYTES} bytes
 */
@ValueObject
public record GroupEntry(String kind, String idempotencyKey, byte[] metadata) {
    /** The most metadata one entry holds: 64 KiB. */
    public static final int MAX_METADATA_BYTES = 64 * 1024;

    /**
     * @throws IllegalArgumentException with {@code E-DDC-59} when the metadata is larger than
     *                                  {@link #MAX_METADATA_BYTES}
     */
    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    public GroupEntry {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        Objects.requireNonNull(metadata, "metadata");
        if (metadata.length > MAX_METADATA_BYTES) {
            throw new IllegalArgumentException(ErrorMessage.error("E-DDC-59")
                    .message("An entry of kind {{kind}} holds {{size}} bytes, more than the {{limit}} bytes of metadata "
                            + "an entry of the instance group may hold.", kind, metadata.length, MAX_METADATA_BYTES)
                    .mitigation("Keep the data in object storage and propose only its object key and positions.")
                    .toString());
        }
        metadata = metadata.clone();
    }

    /** @return a copy of the metadata */
    @Override
    public byte[] metadata() {
        return this.metadata.clone();
    }

    @Override
    public boolean equals(final Object other) {
        return other instanceof final GroupEntry entry && this.kind.equals(entry.kind)
                && this.idempotencyKey.equals(entry.idempotencyKey) && Arrays.equals(this.metadata, entry.metadata);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.kind, this.idempotencyKey, Arrays.hashCode(this.metadata));
    }

    @Override
    public String toString() {
        return "GroupEntry[kind=" + this.kind + ", idempotencyKey=" + this.idempotencyKey + ", metadata="
                + this.metadata.length + " bytes]";
    }
}

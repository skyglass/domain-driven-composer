package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;

import io.github.skyglass.ddc.gateway.operations.domain.GroupEntry;

/** The bytes of an instance group's entry in the Raft log, and of the answer to its proposal. */
final class EntryCodec {
    private static final int FORMAT = 1;

    private EntryCodec() {
    }

    static byte[] encode(final GroupEntry entry) {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeByte(FORMAT);
            out.writeUTF(entry.kind());
            out.writeUTF(entry.idempotencyKey());
            final byte[] metadata = entry.metadata();
            out.writeInt(metadata.length);
            out.write(metadata);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return bytes.toByteArray();
    }

    static GroupEntry decode(final byte[] bytes) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            final int format = in.readByte();
            if (format != FORMAT) {
                throw new IllegalStateException("An entry of the instance group has the unknown format " + format + ".");
            }
            final String kind = in.readUTF();
            final String key = in.readUTF();
            return new GroupEntry(kind, key, in.readNBytes(in.readInt()));
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    static byte[] committed(final long term) {
        return ByteBuffer.allocate(Long.BYTES).putLong(term).array();
    }

    static long committedTerm(final byte[] answer) {
        return ByteBuffer.wrap(answer).getLong();
    }
}

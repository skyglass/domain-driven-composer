package io.github.skyglass.ddc.database.postgresql;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * One message of PostgreSQL's protocol v3 after the startup: a type byte, a length that counts itself, and the body.
 * The relay passes it on as read; only the gateway's own messages are built here.
 */
record PostgresqlMessage(char type, byte[] body) {
    static final int MAX_LENGTH = 1 << 30;

    /** @return the message's body, without its type and length */
    @Override
    public byte[] body() {
        return this.body.clone();
    }

    @Override
    public boolean equals(final Object other) {
        return other instanceof final PostgresqlMessage message && this.type == message.type
                && Arrays.equals(this.body, message.body);
    }

    @Override
    public int hashCode() {
        return 31 * Character.hashCode(this.type) + Arrays.hashCode(this.body);
    }

    @Override
    public String toString() {
        return "PostgresqlMessage[type=" + this.type + ", length=" + this.body.length + "]";
    }

    /**
     * @param input a side of the connection, at the start of a message
     * @return the message
     * @throws IOException if the side closes or sends a length outside the protocol's bounds
     */
    static PostgresqlMessage read(final DataInputStream input) throws IOException {
        final int type = input.read();
        if (type < 0) {
            throw new java.io.EOFException("The connection closed.");
        }
        final int length = input.readInt();
        if (length < Integer.BYTES || length > MAX_LENGTH) {
            throw new IOException("A message of type " + (char) type + " has the invalid length " + length + ".");
        }
        final byte[] body = new byte[length - Integer.BYTES];
        input.readFully(body);
        return new PostgresqlMessage((char) type, body);
    }

    /**
     * @param type the type
     * @param text the body's one null-terminated string, such as a simple query's statement
     * @return the message
     */
    static PostgresqlMessage ofText(final char type, final String text) {
        final byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        return new PostgresqlMessage(type, Arrays.copyOf(bytes, bytes.length + 1));
    }

    /**
     * An error the gateway answers itself, in the database's format.
     *
     * @param severity {@code ERROR}, or {@code FATAL} when the connection ends after it
     * @param sqlState the SQLSTATE
     * @param message  the message with the gateway's error code and mitigation
     * @return the {@code ErrorResponse}
     */
    static PostgresqlMessage error(final String severity, final String sqlState, final String message) {
        final ByteArrayOutputStream body = new ByteArrayOutputStream();
        field(body, 'S', severity);
        field(body, 'V', severity);
        field(body, 'C', sqlState);
        field(body, 'M', message);
        body.write(0);
        return new PostgresqlMessage('E', body.toByteArray());
    }

    private static void field(final ByteArrayOutputStream body, final char code, final String value) {
        body.write(code);
        body.writeBytes(value.getBytes(StandardCharsets.UTF_8));
        body.write(0);
    }

    /** @return the body's first null-terminated string, such as the statement of a simple query */
    String firstText() {
        return text(0);
    }

    /** @return the statement of a {@code Parse}, its second string after the prepared statement's name */
    String parsedStatement() {
        int start = 0;
        while (start < this.body.length && this.body[start] != 0) {
            start++;
        }
        return text(start + 1);
    }

    /** @return the first column of a {@code DataRow}'s values, or empty when it is {@code NULL} */
    String firstValue() {
        final ByteBuffer buffer = ByteBuffer.wrap(this.body);
        buffer.getShort();
        final int length = buffer.getInt();
        return length < 0 ? "" : new String(this.body, buffer.position(), length, StandardCharsets.UTF_8);
    }

    private String text(final int start) {
        int end = start;
        while (end < this.body.length && this.body[end] != 0) {
            end++;
        }
        return new String(this.body, start, Math.max(0, end - start), StandardCharsets.UTF_8);
    }

    /**
     * Writes the message whole, in one write, so that it never interleaves with another message to the same side.
     *
     * @param output the side to write to
     * @throws IOException if the side fails
     */
    void write(final OutputStream output) throws IOException {
        final byte[] bytes = ByteBuffer.allocate(1 + Integer.BYTES + this.body.length).put((byte) this.type)
                .putInt(Integer.BYTES + this.body.length).put(this.body).array();
        output.write(bytes);
        output.flush();
    }
}

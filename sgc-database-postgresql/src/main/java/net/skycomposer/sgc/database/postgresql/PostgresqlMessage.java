package net.skycomposer.sgc.database.postgresql;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.skycomposer.sgc.errors.ErrorMessage;

/**
 * One message of PostgreSQL's protocol v3 after the startup: a type byte, a length that counts itself, and the body.
 * The relay passes it on as read; only the gateway's own messages are built here.
 */
record PostgresqlMessage(char type, byte[] body) {
    static final int MAX_LENGTH = 1 << 30;
    /** The type of a text value. */
    static final int TEXT = 25;
    /** The SQLSTATE of a warning. */
    static final String WARNING = "01000";
    private static final Pattern PARAMETER_MARKER = Pattern.compile("\\$(\\d+)");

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

    /**
     * A warning the gateway answers itself, in the database's format.
     *
     * @param message the message with the gateway's warning code and mitigation
     * @return the {@code NoticeResponse}
     */
    static PostgresqlMessage notice(final String message) {
        final ByteArrayOutputStream body = new ByteArrayOutputStream();
        field(body, 'S', "WARNING");
        field(body, 'V', "WARNING");
        field(body, 'C', WARNING);
        field(body, 'M', message);
        body.write(0);
        return new PostgresqlMessage('N', body.toByteArray());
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
        return secondText();
    }

    /** @return the second text of the body, such as the statement name of a {@code Bind} */
    String secondText() {
        int start = 0;
        while (start < this.body.length && this.body[start] != 0) {
            start++;
        }
        return text(start + 1);
    }

    /** @return the name a {@code Describe} or {@code Close} names, after its kind {@code S} or {@code P} */
    String describedName() {
        return text(1);
    }

    /** @return the kind of a {@code Describe} or {@code Close}: {@code S} for a statement, {@code P} for a portal */
    char describedKind() {
        return this.body.length == 0 ? 0 : (char) this.body[0];
    }

    /** @return the transaction status of a {@code ReadyForQuery}: {@code I}, {@code T}, or {@code E} */
    char transactionStatus() {
        return this.body.length == 0 ? 'I' : (char) this.body[0];
    }

    /** @return the values of a {@code DataRow}, {@code null} for none */
    List<String> values() {
        final ByteBuffer buffer = ByteBuffer.wrap(this.body);
        final int count = buffer.getShort();
        final List<String> values = new ArrayList<>(count);
        for (int column = 0; column < count; column++) {
            final int length = buffer.getInt();
            if (length < 0) {
                values.add(null);
            } else {
                values.add(new String(this.body, buffer.position(), length, StandardCharsets.UTF_8));
                buffer.position(buffer.position() + length);
            }
        }
        return values;
    }

    /**
     * @param code a field code of an {@code ErrorResponse}, such as {@code C} for the SQLSTATE or {@code M} for the
     *             message
     * @return the field's value, or empty when the message has none
     */
    String errorField(final char code) {
        int start = 0;
        while (start < this.body.length && this.body[start] != 0) {
            final int end = textEnd(start + 1);
            if (this.body[start] == code) {
                return new String(this.body, start + 1, end - start - 1, StandardCharsets.UTF_8);
            }
            start = end + 1;
        }
        return "";
    }

    /** @return a message of the type without a body, such as {@code ParseComplete} */
    static PostgresqlMessage empty(final char type) {
        return new PostgresqlMessage(type, new byte[0]);
    }

    /** @return a {@code ReadyForQuery} with the transaction status */
    static PostgresqlMessage ready(final char status) {
        return new PostgresqlMessage('Z', new byte[] { (byte) status });
    }

    /** @return a {@code ParameterDescription} without parameters */
    static PostgresqlMessage noParameters() {
        return new PostgresqlMessage('t', new byte[2]);
    }

    /**
     * @param types the parameters' type OIDs
     * @return a {@code ParameterDescription} of the parameters
     */
    static PostgresqlMessage parameterDescription(final List<Integer> types) {
        final ByteBuffer body = ByteBuffer.allocate(Short.BYTES + Integer.BYTES * types.size());
        body.putShort((short) types.size());
        types.forEach(body::putInt);
        return new PostgresqlMessage('t', body.array());
    }

    /**
     * @return the parameter types of a {@code Parse}: the ones it names, a type it leaves open ({@code 0}) and each
     *         further marker {@code $n} of its statement as text
     */
    List<Integer> parsedParameterTypes() {
        final String statement = parsedStatement();
        final ByteBuffer buffer = ByteBuffer.wrap(this.body);
        buffer.position(textEnd(textEnd(0) + 1) + 1);
        final int named = buffer.remaining() >= Short.BYTES ? buffer.getShort() : 0;
        final List<Integer> types = new ArrayList<>();
        for (int parameter = 0; parameter < named; parameter++) {
            final int type = buffer.getInt();
            types.add(type == 0 ? TEXT : type);
        }
        final Matcher marker = PARAMETER_MARKER.matcher(statement);
        int highest = 0;
        while (marker.find()) {
            highest = Math.max(highest, Integer.parseInt(marker.group(1)));
        }
        while (types.size() < highest) {
            types.add(TEXT);
        }
        return types;
    }

    /**
     * @return the text values of a {@code Bind}'s parameters, {@code null} for SQL {@code NULL}
     * @throws IllegalArgumentException with {@code E-PG-10} when a value is in binary format
     */
    List<String> boundValues() {
        final ByteBuffer buffer = ByteBuffer.wrap(this.body);
        buffer.position(textEnd(textEnd(0) + 1) + 1);
        final int formatCount = buffer.getShort();
        final short[] formats = new short[formatCount];
        for (int format = 0; format < formatCount; format++) {
            formats[format] = buffer.getShort();
        }
        final int count = buffer.getShort();
        final List<String> values = new ArrayList<>(count);
        for (int parameter = 0; parameter < count; parameter++) {
            final int length = buffer.getInt();
            if (length < 0) {
                values.add(null);
                continue;
            }
            final int formatIndex = formatCount == 1 ? 0 : parameter;
            final short format = formatCount == 0 ? 0 : formats[formatIndex];
            if (format != 0) {
                throw new IllegalArgumentException(ErrorMessage.error("E-PG-10")
                        .message("The parameter ${{parameter|uq}} of an asynchronous write is bound in binary format.",
                                parameter + 1)
                        .mitigation("Bind the parameters of an asynchronous write as text, as the driver does by "
                                + "default, or write synchronously.")
                        .toString());
            }
            values.add(new String(this.body, buffer.position(), length, StandardCharsets.UTF_8));
            buffer.position(buffer.position() + length);
        }
        return values;
    }

    /** @return a {@code RowDescription} of text columns */
    static PostgresqlMessage rowDescription(final List<String> columns) {
        final ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes(ByteBuffer.allocate(Short.BYTES).putShort((short) columns.size()).array());
        for (final String column : columns) {
            body.writeBytes(column.getBytes(StandardCharsets.UTF_8));
            body.write(0);
            body.writeBytes(ByteBuffer.allocate(18).putInt(0).putShort((short) 0).putInt(TEXT).putShort((short) -1)
                    .putInt(-1).putShort((short) 0).array());
        }
        return new PostgresqlMessage('T', body.toByteArray());
    }

    /** @return a {@code DataRow} of text values, {@code null} for none */
    static PostgresqlMessage dataRow(final List<String> values) {
        final ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes(ByteBuffer.allocate(Short.BYTES).putShort((short) values.size()).array());
        for (final String value : values) {
            if (value == null) {
                body.writeBytes(ByteBuffer.allocate(Integer.BYTES).putInt(-1).array());
            } else {
                final byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                body.writeBytes(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
                body.writeBytes(bytes);
            }
        }
        return new PostgresqlMessage('D', body.toByteArray());
    }

    /** Writes messages in one write, so no other message comes between them. */
    static void writeAll(final OutputStream output, final List<PostgresqlMessage> messages) throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        for (final PostgresqlMessage message : messages) {
            bytes.write(message.type);
            bytes.writeBytes(ByteBuffer.allocate(Integer.BYTES).putInt(Integer.BYTES + message.body.length).array());
            bytes.writeBytes(message.body);
        }
        output.write(bytes.toByteArray());
        output.flush();
    }

    /** @return the first column of a {@code DataRow}'s values, or empty when it is {@code NULL} */
    String firstValue() {
        final ByteBuffer buffer = ByteBuffer.wrap(this.body);
        buffer.getShort();
        final int length = buffer.getInt();
        return length < 0 ? "" : new String(this.body, buffer.position(), length, StandardCharsets.UTF_8);
    }

    private String text(final int start) {
        if (start >= this.body.length) {
            return "";
        }
        return new String(this.body, start, textEnd(start) - start, StandardCharsets.UTF_8);
    }

    private int textEnd(final int start) {
        int end = start;
        while (end < this.body.length && this.body[end] != 0) {
            end++;
        }
        return end;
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

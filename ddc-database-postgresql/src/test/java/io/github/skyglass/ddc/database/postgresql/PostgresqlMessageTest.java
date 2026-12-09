package io.github.skyglass.ddc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;

import org.junit.jupiter.api.Test;

class PostgresqlMessageTest {
    @Test
    void readsWhatItWrote() throws IOException {
        final ByteArrayOutputStream written = new ByteArrayOutputStream();
        PostgresqlMessage.ofText('Q', "SELECT 1").write(written);
        final PostgresqlMessage read = PostgresqlMessage.read(input(written.toByteArray()));
        assertThat(read).isEqualTo(PostgresqlMessage.ofText('Q', "SELECT 1"))
                .hasSameHashCodeAs(PostgresqlMessage.ofText('Q', "SELECT 1"))
                .isNotEqualTo(PostgresqlMessage.ofText('Q', "SELECT 2")).isNotEqualTo("SELECT 1");
        assertThat(read.firstText()).isEqualTo("SELECT 1");
        assertThat(read).hasToString("PostgresqlMessage[type=Q, length=9]");
    }

    @Test
    void refusesAClosedConnectionAndALengthOutsideTheProtocol() {
        assertThatExceptionOfType(EOFException.class).isThrownBy(() -> PostgresqlMessage.read(input(new byte[0])));
        assertThatExceptionOfType(IOException.class)
                .isThrownBy(() -> PostgresqlMessage.read(input(ByteBuffer.allocate(5).put((byte) 'Q').putInt(2)
                        .array())))
                .withMessage("A message of type Q has the invalid length 2.");
        assertThatExceptionOfType(IOException.class).isThrownBy(() -> PostgresqlMessage.read(
                input(ByteBuffer.allocate(5).put((byte) 'Q').putInt(PostgresqlMessage.MAX_LENGTH + 1).array())));
    }

    @Test
    void readsANullFirstValueAsEmpty() {
        final PostgresqlMessage row = new PostgresqlMessage('D',
                ByteBuffer.allocate(6).putShort((short) 1).putInt(-1).array());
        assertThat(row.firstValue()).isEmpty();
        assertThat(row.body()).isNotSameAs(row.body());
    }

    private static DataInputStream input(final byte[] bytes) {
        return new DataInputStream(new ByteArrayInputStream(bytes));
    }
}

package io.github.skyglass.ddc.database.postgresql;

import java.io.IOException;
import java.nio.ByteBuffer;

import io.github.skyglass.ddc.database.spi.LoginForwarder;
import io.github.skyglass.ddc.database.spi.ProtocolStreams;

/**
 * Relays a password login end to end (ADR-58): every authentication request of PostgreSQL goes to the client, and the
 * client's answer back, so SCRAM and its channel binding run between the client and the database, and the gateway
 * never holds a reusable secret. The login ends with the database's {@code ReadyForQuery}, which the session relay
 * passes on after it learned the session's schema, or with its error.
 */
final class PostgresqlLoginForwarder implements LoginForwarder {
    private static final int AUTHENTICATION_OK = 0;
    /** SASL's last message carries the server's proof and needs no answer; every other request needs one. */
    private static final int SASL_FINAL = 12;

    @Override
    // [impl -> dsn~forwarded-client-login~1]
    public boolean forward(final ProtocolStreams client, final ProtocolStreams database) throws IOException {
        while (true) {
            final PostgresqlMessage message = PostgresqlMessage.read(database.input());
            switch (message.type()) {
                case 'Z' -> {
                    return true;
                }
                case 'E' -> {
                    message.write(client.output());
                    return false;
                }
                case 'R' -> {
                    message.write(client.output());
                    final int kind = ByteBuffer.wrap(message.body()).getInt();
                    if (kind != AUTHENTICATION_OK && kind != SASL_FINAL) {
                        PostgresqlMessage.read(client.input()).write(database.output());
                    }
                }
                default -> message.write(client.output());
            }
        }
    }
}

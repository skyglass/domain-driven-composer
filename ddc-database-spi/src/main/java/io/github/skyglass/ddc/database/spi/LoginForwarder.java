package io.github.skyglass.ddc.database.spi;

import java.io.IOException;

/**
 * Forwards a client's own login to the reference database, which authenticates it (ADR-58): the gateway relays the
 * authentication exchange and holds no login of its own for client sessions.
 */
public interface LoginForwarder {
    /**
     * Relays the login exchange until the database accepts or refuses it.
     *
     * @param client   the client's side of the connection, after its startup message
     * @param database the reference database's side, after the forwarded startup message
     * @return whether the database accepted the login
     * @throws IOException if either side fails
     */
    boolean forward(ProtocolStreams client, ProtocolStreams database) throws IOException;
}

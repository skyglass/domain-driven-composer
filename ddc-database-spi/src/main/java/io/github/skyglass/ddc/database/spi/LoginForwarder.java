package io.github.skyglass.ddc.database.spi;

import java.io.IOException;

/**
 * Forwards a client's own login to the reference database, which authenticates it (ADR-58): the gateway relays the
 * authentication exchange and holds no login of its own for client sessions. A role that the database lets log in only
 * with a token gives its token, or a client secret, as its password, and the gateway sends the token on.
 */
public interface LoginForwarder {
    /**
     * Relays the login exchange until the database accepts or refuses it.
     *
     * @param client   the client's side of the connection, after its startup message
     * @param database the reference database's side, after the forwarded startup message
     * @param user     the user the client's startup message names
     * @param session  the gateway's decisions for the connection, among them its token logins
     * @return whether the database accepted the login, and when the gateway ends the session
     * @throws IOException if either side fails
     */
    ForwardedLogin forward(ProtocolStreams client, ProtocolStreams database, String user, ProtocolSession session)
            throws IOException;
}

package io.github.skyglass.ddc.database.spi;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;

/**
 * The database's own wire protocol, served by its plugin, which the gateway finds by its name with
 * {@link java.util.ServiceLoader} (ADR-57). The gateway's connector accepts the connections and ends their TLS; the
 * plugin reads what a connection's first bytes ask for, then relays the client's login and statements to the reference
 * database without rewriting them, and asks the gateway's {@link ProtocolSession} for everything else.
 */
public interface WireProtocolServer {
    /** @return the plugin's name, as the gateway chooses it with {@code ddc.gateway.database}, such as {@code postgresql} */
    String name();

    /** @return the TLS application protocols (ALPN) the protocol's clients ask for, such as {@code postgresql} */
    List<String> applicationProtocols();

    /**
     * Reads what a new connection's first bytes ask for.
     *
     * @param first the bytes read so far, from their position to their limit; left unchanged
     * @return what the connector does next
     */
    ConnectionOpening open(ByteBuffer first);

    /**
     * Serves one client connection until either side closes it.
     *
     * @param client    the connection's streams, after its opening
     * @param encrypted whether the client's connection runs over TLS
     * @param session   what the gateway decides for this connection
     * @throws IOException if the connection fails
     */
    void serve(ProtocolStreams client, boolean encrypted, ProtocolSession session) throws IOException;

    /** @return how the plugin forwards a client's own login to the database, which its sessions use (ADR-58) */
    LoginForwarder logins();
}

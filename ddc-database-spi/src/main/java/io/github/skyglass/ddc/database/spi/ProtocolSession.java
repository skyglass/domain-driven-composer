package io.github.skyglass.ddc.database.spi;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;

import javax.net.ssl.SSLContext;

/** What the gateway decides for one client connection that a {@link WireProtocolServer} serves. */
public interface ProtocolSession {
    /** @return the TLS towards the reference database, which verifies its certificate and host name (ADR-161) */
    SSLContext referenceTls();

    /** @return the gateway's threads for the session's work, so the plugin starts none of its own (ADR-55) */
    Executor threads();

    /** @return how long connecting to the reference database and its login may take */
    Duration loginTimeout();

    /**
     * @param database the database the client's login names
     * @return the reference database the session connects to
     * @throws IllegalArgumentException with an error code if no reference can serve it
     */
    ReferenceEndpoint open(String database);

    /** @return every reference database, for a cancel request that names none */
    List<ReferenceEndpoint> references();

    /**
     * Decides whether a statement may pass through (ADR-177).
     *
     * @param statement     the statement as the client sent it
     * @param sessionSchema the session's schema, its first schema on the search path
     * @param reference     the reference the session is connected to
     * @return why the statement is refused, with its error code and mitigation; empty when it passes through
     */
    Optional<String> refusal(String statement, String sessionSchema, String reference);
}

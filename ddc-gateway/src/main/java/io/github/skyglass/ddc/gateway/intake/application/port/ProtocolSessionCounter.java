package io.github.skyglass.ddc.gateway.intake.application.port;

import java.util.function.IntSupplier;

import org.jmolecules.architecture.hexagonal.Port;

/**
 * Counts one instance's protocol sessions (ADR-181): the open ones ({@code ddc.gateway.protocol.sessions.open}), the
 * refused ones by reason ({@code ddc.gateway.protocol.sessions.refused}), and the logins by kind and outcome
 * ({@code ddc.gateway.protocol.logins}), and the open results the gateway released or closed after their clients
 * stopped reading them ({@code ddc.gateway.ws.idle-cursors}, ADR-187).
 */
@Port
public interface ProtocolSessionCounter {
    /**
     * @param protocol     the protocol whose sessions are watched, which the meter carries as its tag
     *                     {@code protocol}
     * @param openSessions the sessions of that protocol open now, read whenever the counter is read
     */
    void watchOpen(String protocol, IntSupplier openSessions);

    /**
     * @param protocol the protocol the refused session spoke
     * @param reason   why a session was refused: {@code limit} or {@code drain}
     */
    void refused(String protocol, String reason);

    /**
     * @param protocol the protocol the client logged in with
     * @param kind     how the client logged in: {@code password}, {@code token}, or {@code client-secret}
     * @param accepted whether the login was accepted
     */
    void login(String protocol, String kind, boolean accepted);

    /**
     * @param outcome what happened to the open result: {@code released}, its rest kept in memory, or {@code closed},
     *                its rest above the limit
     */
    void idleCursor(String outcome);
}

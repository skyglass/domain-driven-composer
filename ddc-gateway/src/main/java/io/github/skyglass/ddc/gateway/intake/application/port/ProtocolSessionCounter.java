package io.github.skyglass.ddc.gateway.intake.application.port;

import java.util.function.IntSupplier;

import org.jmolecules.architecture.hexagonal.Port;

/**
 * Counts one instance's protocol sessions (ADR-181): the open ones ({@code ddc.gateway.protocol.sessions.open}), the
 * refused ones by reason ({@code ddc.gateway.protocol.sessions.refused}), and the logins by kind and outcome
 * ({@code ddc.gateway.protocol.logins}).
 */
@Port
public interface ProtocolSessionCounter {
    /** @param openSessions the sessions open now, read whenever the counter is read */
    void watchOpen(IntSupplier openSessions);

    /** @param reason why a session was refused: {@code limit} or {@code drain} */
    void refused(String reason);

    /**
     * @param kind     how the client logged in: {@code password}, {@code token}, or {@code client-secret}
     * @param accepted whether the login was accepted
     */
    void login(String kind, boolean accepted);
}

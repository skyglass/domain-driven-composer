package net.skycomposer.sgc.database.spi;

import java.util.Optional;

/**
 * The gateway's decisions on the statements of one client session, which keep what its open transaction holds: its
 * write mode and its asynchronous writes until it ends (ADR-149, ADR-150). One instance serves one session, on the
 * thread that reads its requests.
 */
public interface ClientStatements {
    /**
     * @param statement  the statement, as it arrives or, when the gateway deferred it, as it runs
     * @param searchPath the session's search path, where an unqualified name is found
     * @return the gateway's answer: a refusal with its SQLSTATE and error code, {@link GatewayAnswer.Deferred} for a
     *         statement it answers when it runs, its answer when it runs; empty when it passes through
     */
    Optional<GatewayAnswer> decide(ClientStatement statement, SessionSearchPath searchPath);
}

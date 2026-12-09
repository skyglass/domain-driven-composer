package io.github.skyglass.ddc.gateway.intake.application.port;

import java.util.Optional;

import org.jmolecules.architecture.hexagonal.Port;

import io.github.skyglass.ddc.gateway.intake.domain.GatewayStatement;

/** The gateway's grammar of its own statements (ADR-66); any other text is not the gateway's. */
@Port
public interface GatewayStatementParser {
    /**
     * @param statement a statement as the client sent it
     * @return whether it may be one of the gateway's statements, cheaply, before it is parsed
     */
    boolean mayBeGatewayStatement(String statement);

    /**
     * @param statement a statement as the client sent it
     * @return the gateway's statement it is, or empty when it is not the gateway's
     */
    Optional<GatewayStatement> parse(String statement);
}

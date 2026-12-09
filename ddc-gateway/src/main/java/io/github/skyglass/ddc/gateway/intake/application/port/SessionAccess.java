package io.github.skyglass.ddc.gateway.intake.application.port;

import java.util.Optional;

import org.jmolecules.architecture.hexagonal.Port;

import io.github.skyglass.ddc.gateway.intake.domain.Refusal;
import io.github.skyglass.ddc.gateway.intake.domain.SessionFacts;

/** The client's own session on its reference database, for one gateway statement (ADR-173). */
@Port
public interface SessionAccess {
    /**
     * @param schema the schema the statement names
     * @return what the session tells about itself and the schema
     */
    SessionFacts facts(String schema);

    /**
     * @param schema the schema to create in the client's own session, as its grants allow
     * @return the database's refusal, or empty when the schema was created
     */
    Optional<Refusal> createSchema(String schema);
}

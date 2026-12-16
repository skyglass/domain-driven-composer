package net.skycomposer.sgc.gateway.intake.application.port;

import java.util.Set;

import org.jmolecules.architecture.hexagonal.Port;

import net.skycomposer.sgc.gateway.intake.domain.SessionFacts;

/** The client's own session on its reference database, for one gateway statement (ADR-173). */
@Port
public interface SessionAccess {
    /**
     * @param schemas the schemas to ask about
     * @return what the session tells about itself, and which of the schemas exist and its role may use
     */
    SessionFacts facts(Set<String> schemas);
}

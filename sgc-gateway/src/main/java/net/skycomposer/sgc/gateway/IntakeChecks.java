package net.skycomposer.sgc.gateway;

import java.util.Optional;
import java.util.Set;

import net.skycomposer.sgc.database.spi.GatewayAnswer;
import net.skycomposer.sgc.database.spi.SessionSearchPath;
import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.database.spi.StatementTooComplexException;

/**
 * The checks of a write before it is buffered, which the write intake owns (ADR-208), and the refusal of a statement
 * nested too deeply (ADR-207). It is shared support: the statement intake calls it, and the write intake implements it,
 * so neither module depends on the other.
 */
public interface IntakeChecks {

    /**
     * @param reference  the reference the write goes to
     * @param analysis   the write's analysis, with the values bound to its parameters when they are known
     * @param searchPath the session's schema and search path
     * @return PostgreSQL's refusal of the write, when it is certain, or the refusal of a write that cannot be taken
     *         asynchronously by its form; empty when the write passes
     */
    Optional<GatewayAnswer.Refused> refusal(String reference, StatementAnalysis analysis, SessionSearchPath searchPath);

    /**
     * @param reference the schema's reference
     * @param schema    a schema the gateway has not buffered before
     * @return why the schema may not take asynchronous writes; empty when the gateway may register it as buffered
     */
    Optional<GatewayAnswer.Refused> registrationRefusal(String reference, String schema);

    /**
     * @param tooComplex the nesting the grammar refused
     * @return the refusal with PostgreSQL's SQLSTATE {@code 54001}
     */
    GatewayAnswer.Refused tooComplex(StatementTooComplexException tooComplex);

    /**
     * Forgets the cached structures of schemas whose structure a statement changes.
     *
     * @param reference the reference of the schemas
     * @param schemas   the schemas
     */
    void structuresChanged(String reference, Set<String> schemas);
}

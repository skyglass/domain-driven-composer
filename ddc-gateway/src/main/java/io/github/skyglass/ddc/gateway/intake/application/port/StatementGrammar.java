package io.github.skyglass.ddc.gateway.intake.application.port;

import org.jmolecules.architecture.hexagonal.Port;

import io.github.skyglass.ddc.database.spi.StatementAnalysis;

/**
 * The grammar of the reference database, which analyzes a statement (ADR-178).
 */
@Port
public interface StatementGrammar {
    /**
     * @param sql one statement, or several separated by semicolons
     * @return its kind and the relations it names
     * @throws io.github.skyglass.ddc.database.spi.StatementTooComplexException when it is nested deeper than the limit
     *                                                                          of {@code ddc.gateway.intake.max-expression-depth}
     */
    StatementAnalysis analyze(String sql);
}

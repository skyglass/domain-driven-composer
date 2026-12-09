package io.github.skyglass.ddc.database.spi;

/**
 * The analysis of one database's statements with the plugin's own grammar, which the gateway finds by its name with
 * {@link java.util.ServiceLoader} (ADR-178). A statement outside the grammar is {@link StatementKind#UNRECOGNIZED},
 * never an error, so the analysis is conservative by construction.
 */
public interface StatementAnalyzer {
    /** @return the plugin's name, as the gateway chooses it with {@code ddc.gateway.database}, such as {@code postgresql} */
    String name();

    /**
     * Analyzes the statements of one request.
     *
     * @param sql one statement, or several separated by semicolons
     * @return their kind and every relation they name
     */
    StatementAnalysis analyze(String sql);
}

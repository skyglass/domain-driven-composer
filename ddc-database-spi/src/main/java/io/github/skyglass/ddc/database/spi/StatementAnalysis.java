package io.github.skyglass.ddc.database.spi;

import java.util.Set;

/**
 * What a plugin's grammar found in a request (ADR-178).
 *
 * @param kind      what the request does: the strongest kind of its statements
 * @param relations every relation it names, in its targets, its sources, and its subqueries
 */
public record StatementAnalysis(StatementKind kind, Set<RelationName> relations) {

    /** Copies the relations, so the analysis cannot change. */
    public StatementAnalysis {
        relations = Set.copyOf(relations);
    }

    /** @return the analysis of a statement outside the grammar */
    public static StatementAnalysis unrecognized() {
        return new StatementAnalysis(StatementKind.UNRECOGNIZED, Set.of());
    }
}

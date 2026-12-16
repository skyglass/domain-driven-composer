package net.skycomposer.sgc.database.spi;

import java.util.List;
import java.util.Set;

/**
 * What a plugin's grammar found in a request (ADR-178).
 *
 * @param kind       what the request does: the strongest kind of its statements
 * @param relations  every relation it names, in its targets, its sources, and its subqueries
 * @param references the names a single write statement uses, for the checks of its structures (ADR-208)
 * @param plainWrite whether the request is one {@code INSERT} of a {@code VALUES} list, {@code UPDATE}, {@code DELETE},
 *                   or {@code MERGE}, without {@code RETURNING}: a write whose answer is its row count alone, which can
 *                   be applied later as it was sent
 */
public record StatementAnalysis(StatementKind kind, Set<RelationName> relations, StructureReferences references,
        boolean plainWrite) {

    /** Copies the relations, so the analysis cannot change. */
    public StatementAnalysis {
        relations = Set.copyOf(relations);
    }

    /**
     * @param kind       what the request does
     * @param relations  every relation it names
     * @param references the names a single write statement uses
     */
    public StatementAnalysis(final StatementKind kind, final Set<RelationName> relations,
            final StructureReferences references) {
        this(kind, relations, references, false);
    }

    /**
     * @param kind      what the request does
     * @param relations every relation it names
     */
    public StatementAnalysis(final StatementKind kind, final Set<RelationName> relations) {
        this(kind, relations, StructureReferences.none());
    }

    /** @return the analysis of a statement outside the grammar */
    public static StatementAnalysis unrecognized() {
        return new StatementAnalysis(StatementKind.UNRECOGNIZED, Set.of());
    }

    /**
     * @param values the values bound to the statement's parameters, in order
     * @return the analysis with the values in place of the parameters (see {@link StructureReferences#bound})
     */
    public StatementAnalysis bound(final List<String> values) {
        return new StatementAnalysis(this.kind, this.relations, this.references.bound(values), this.plainWrite);
    }
}

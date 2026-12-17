package net.skycomposer.sgc.gateway.access.domain;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.jmolecules.ddd.annotation.ValueObject;

import net.skycomposer.sgc.database.spi.RelationName;
import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.database.spi.StructureReferences;

/**
 * An asynchronous write as the grant snapshot decides it: what it does to which table, the columns it writes and reads,
 * and what the snapshot cannot decide about it (ADR-146).
 *
 * @param kind           what it does
 * @param schema         its table's schema
 * @param table          its table
 * @param written        the columns it writes by name; empty for an {@code INSERT} without a column list, which writes
 *                       every column
 * @param read           the columns of its table it reads, in {@code WHERE}, {@code RETURNING}, or its values
 * @param otherRelations whether it reads a relation other than its table
 * @param subqueries     whether it has a subquery
 * @param functions      the functions it calls, each with its schema when the call names one ({@code schema.name})
 */
@ValueObject
public record GrantedWrite(Kind kind, String schema, String table, List<String> written, Set<String> read,
        boolean otherRelations, boolean subqueries, Set<String> functions) {
    private static final Set<String> SEQUENCE_FUNCTIONS = Set.of("nextval", "setval", "currval", "lastval");
    private static final String CATALOG = "pg_catalog.";
    private static final Pattern VERB = Pattern.compile(
            "\\s*+(?:/\\*(?:[^*]|\\*(?!/))*+\\*/\\s*+)*+(INSERT|UPDATE|DELETE|MERGE)\\b", Pattern.CASE_INSENSITIVE);
    /** The verb of a write after a {@code WITH} clause. */
    private static final Pattern WRITE_VERB = Pattern.compile("\\)\\s*+(INSERT|UPDATE|DELETE|MERGE)\\b",
            Pattern.CASE_INSENSITIVE);

    /** What a write does. */
    public enum Kind {
        /** adds rows */
        INSERT,
        /** changes rows */
        UPDATE,
        /** removes rows */
        DELETE,
        /** merges rows, which the snapshot cannot decide */
        MERGE
    }

    /** Validates the write and copies its columns. */
    public GrantedWrite {
        Objects.requireNonNull(kind, "kind must not be null");
        Objects.requireNonNull(schema, "schema must not be null");
        Objects.requireNonNull(table, "table must not be null");
        written = List.copyOf(written);
        read = Set.copyOf(read);
        functions = Set.copyOf(functions);
    }

    /**
     * @param sql      the write as the client sent it
     * @param schema   the schema of its table, as the session resolves it
     * @param analysis what the grammar found in it
     * @return the write as the snapshot decides it; empty when it writes no table, such as a statement outside the
     *         grammar
     */
    public static Optional<GrantedWrite> from(final String sql, final String schema, final StatementAnalysis analysis) {
        final StructureReferences references = analysis.references();
        final Optional<StructureReferences.ScopeItem> target = references.target();
        if (target.isEmpty()) {
            return Optional.empty();
        }
        final Kind kind = kind(sql);
        final RelationName relation = target.get().relation();
        final String exposed = target.get().exposedName();
        final Set<String> read = references.columns().stream()
                .filter(column -> column.qualifier().isEmpty() || column.qualifier().getLast().equals(exposed))
                .map(StructureReferences.ColumnReference::name).collect(Collectors.toSet());
        final boolean others = !references.resolvable() || references.scope().size() > 1
                || analysis.relations().stream().anyMatch(other -> !other.equals(relation));
        final Set<String> functions = references.functions().stream()
                .map(function -> function.schema().map(name -> name + ".").orElse("") + function.name())
                .collect(Collectors.toSet());
        return Optional.of(new GrantedWrite(kind, relation.schema().orElse(schema), relation.name(),
                references.targetColumns(), read, others, references.subqueries(), functions));
    }

    /** @return whether it writes every column of its table, as an {@code INSERT} without a column list does */
    public boolean everyColumn() {
        return this.kind == Kind.INSERT && this.written.isEmpty();
    }

    /** @return what the snapshot cannot decide about the write; empty when it can decide it */
    public Optional<String> undecidable() {
        if (this.kind == Kind.MERGE) {
            return Optional.of("a MERGE");
        }
        if (this.otherRelations || this.subqueries) {
            return Optional.of("a write that reads another relation or has a subquery");
        }
        return this.functions.stream().filter(GrantedWrite::undecidable).sorted().findFirst()
                .map(function -> "a call of " + function);
    }

    private static boolean undecidable(final String function) {
        final String name = function.substring(function.lastIndexOf('.') + 1);
        return SEQUENCE_FUNCTIONS.contains(name) || function.contains(".") && !function.startsWith(CATALOG);
    }

    private static Kind kind(final String sql) {
        final Matcher verb = VERB.matcher(sql);
        if (verb.lookingAt()) {
            return Kind.valueOf(verb.group(1).toUpperCase(Locale.ROOT));
        }
        final Matcher within = WRITE_VERB.matcher(sql);
        return within.find() ? Kind.valueOf(within.group(1).toUpperCase(Locale.ROOT)) : Kind.MERGE;
    }
}

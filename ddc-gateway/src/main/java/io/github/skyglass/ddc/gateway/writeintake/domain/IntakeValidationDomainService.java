package io.github.skyglass.ddc.gateway.writeintake.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.jmolecules.ddd.annotation.Service;

import io.github.skyglass.ddc.database.spi.RelationName;
import io.github.skyglass.ddc.database.spi.SessionSearchPath;
import io.github.skyglass.ddc.database.spi.StructureCatalog.ColumnType;
import io.github.skyglass.ddc.database.spi.StructureCatalog.FunctionArity;
import io.github.skyglass.ddc.database.spi.StructureCatalog.RelationStructure;
import io.github.skyglass.ddc.database.spi.StructureCatalog.TypeAssignments;
import io.github.skyglass.ddc.database.spi.StructureCatalog.TypeCategory;
import io.github.skyglass.ddc.database.spi.StructureReferences;
import io.github.skyglass.ddc.database.spi.StructureReferences.Assignment;
import io.github.skyglass.ddc.database.spi.StructureReferences.ColumnReference;
import io.github.skyglass.ddc.database.spi.StructureReferences.FunctionReference;
import io.github.skyglass.ddc.database.spi.StructureReferences.ScopeItem;
import io.github.skyglass.ddc.database.spi.StructureReferences.ValueExpression;
import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * Checks the names of a write against the structures of its reference database, and refuses only what the database
 * certainly refuses, with the database's own SQLSTATE ({@code dom~intake-validation-domain-service~1}, ADR-208): a name
 * the catalog could not answer for, a scope the grammar could not resolve, or a search path that is not known in full
 * passes, and the database decides.
 */
@Service
public final class IntakeValidationDomainService {
    static final String UNKNOWN_TABLE = "unknown-table";
    static final String UNKNOWN_COLUMN = "unknown-column";
    static final String UNKNOWN_FUNCTION = "unknown-function";
    static final String AMBIGUOUS_COLUMN = "ambiguous-column";
    static final String WRONG_TYPE = "type";
    static final String INVALID_VALUE = "value";

    /** SQL's value functions, which a statement names without brackets, like a column. */
    private static final Set<String> VALUE_FUNCTIONS = Set.of("current_catalog", "current_date", "current_role",
            "current_schema", "current_time", "current_timestamp", "current_user", "localtime", "localtimestamp",
            "session_user", "system_user", "user");
    /** The schema every PostgreSQL session searches; a path without it is not known in full. */
    private static final String CATALOG_SCHEMA = "pg_catalog";

    /**
     * @param references the names the write uses
     * @param searchPath the session's schema and search path
     * @param structures the structures of the write's reference database
     * @return the refusal of the first name the database would certainly refuse; empty when the write passes
     */
    // [impl -> dsn~intake-refuses-only-what-the-database-certainly-refuses~1]
    public Optional<IntakeRefusal> check(final StructureReferences references, final SessionSearchPath searchPath,
            final StructureView structures) {
        final boolean completePath = searchPath.schemas().contains(CATALOG_SCHEMA) && !searchPath.temporary();
        final List<Resolved> scope = new ArrayList<>();
        for (final ScopeItem item : references.scope()) {
            final StructureLookup<Resolved> lookup = resolve(item, completePath, searchPath, structures);
            if (lookup instanceof StructureLookup.Missing) {
                return Optional.of(unknownTable(item.relation()));
            }
            lookup.foundValue().ifPresent(scope::add);
        }
        final Optional<IntakeRefusal> target = targetColumns(references, scope);
        if (target.isPresent()) {
            return target;
        }
        final boolean resolved = references.resolvable() && scope.size() == references.scope().size();
        if (resolved) {
            final Optional<IntakeRefusal> column = references.columns().stream()
                    .map(reference -> column(reference, scope, references.mergedColumns())).flatMap(Optional::stream)
                    .findFirst();
            if (column.isPresent()) {
                return column;
            }
        }
        final Optional<IntakeRefusal> function = references.functions().stream()
                .map(call -> function(call, completePath, searchPath, structures,
                        resolved ? Optional.of(scope) : Optional.empty()))
                .flatMap(Optional::stream).findFirst();
        if (function.isPresent() || !resolved) {
            return function;
        }
        return values(references, scope, structures);
    }

    /** Checks each value the write assigns against the type of its column. */
    private static Optional<IntakeRefusal> values(final StructureReferences references, final List<Resolved> scope,
            final StructureView structures) {
        final Optional<Resolved> target = references.target().flatMap(item -> scope.stream()
                .filter(resolved -> resolved.item().equals(item)).findFirst());
        if (target.isEmpty()) {
            return Optional.empty();
        }
        final Values values = new Values(scope, references.mergedColumns(), structures);
        for (final Assignment assignment : references.assignments()) {
            final ColumnType column = target.get().types().get(assignment.column());
            if (column != null) {
                final Optional<IntakeRefusal> refusal = values.check(assignment.column(), column, assignment.value());
                if (refusal.isPresent()) {
                    return refusal;
                }
            }
        }
        return Optional.empty();
    }

    private static StructureLookup<Resolved> resolve(final ScopeItem item, final boolean completePath,
            final SessionSearchPath searchPath, final StructureView structures) {
        final RelationName relation = item.relation();
        if (relation.schema().isPresent()) {
            return resolved(item, relation.schema().get(), structures.relation(relation.schema().get(),
                    relation.name()));
        }
        if (!completePath) {
            return StructureLookup.unknown();
        }
        for (final String schema : searchPath.schemas()) {
            final StructureLookup<Resolved> lookup = resolved(item, schema, structures.relation(schema,
                    relation.name()));
            if (!(lookup instanceof StructureLookup.Missing)) {
                return lookup;
            }
        }
        return StructureLookup.missing();
    }

    private static StructureLookup<Resolved> resolved(final ScopeItem item, final String schema,
            final StructureLookup<RelationStructure> structure) {
        return switch (structure) {
            case final StructureLookup.Found<RelationStructure> found ->
                StructureLookup.found(new Resolved(item, schema, found.value().columns(),
                        found.value().compositeColumns(), found.value().types()));
            case StructureLookup.Missing<RelationStructure> _ -> StructureLookup.missing();
            case StructureLookup.Unknown<RelationStructure> _ -> StructureLookup.unknown();
        };
    }

    private static Optional<IntakeRefusal> targetColumns(final StructureReferences references,
            final List<Resolved> scope) {
        if (references.target().isEmpty()) {
            return Optional.empty();
        }
        final Optional<Resolved> target = scope.stream().filter(resolved -> resolved.item()
                .equals(references.target().get())).findFirst();
        return target.flatMap(resolved -> references.targetColumns().stream()
                .filter(column -> !resolved.columns().contains(column)).findFirst()
                .map(column -> unknownColumn(column, resolved.item().relation().name())));
    }

    private static Optional<IntakeRefusal> column(final ColumnReference reference, final List<Resolved> scope,
            final Set<String> merged) {
        final List<String> qualifier = reference.qualifier();
        final String name = reference.name();
        if (qualifier.isEmpty()) {
            if (VALUE_FUNCTIONS.contains(name) || merged.contains(name)
                    || scope.stream().anyMatch(resolved -> resolved.item().exposedName().equals(name))) {
                return Optional.empty();
            }
            final List<Resolved> having = scope.stream().filter(resolved -> resolved.columns().contains(name))
                    .toList();
            if (having.isEmpty()) {
                return Optional.of(unknownColumn(name, null));
            }
            return having.size() > 1 ? Optional.of(ambiguousColumn(name)) : Optional.empty();
        }
        final List<Resolved> qualified = scope.stream().filter(resolved -> qualifies(resolved, qualifier)).toList();
        if (qualified.size() != 1 || qualified.getFirst().columns().contains(name)) {
            return Optional.empty();
        }
        return Optional.of(unknownColumn(name, String.join(".", qualifier)));
    }

    private static boolean qualifies(final Resolved resolved, final List<String> qualifier) {
        if (qualifier.size() == 1) {
            return resolved.item().exposedName().equals(qualifier.getFirst());
        }
        return qualifier.size() == 2 && resolved.item().alias().isEmpty()
                && resolved.schema().equals(qualifier.getFirst())
                && resolved.item().relation().name().equals(qualifier.getLast());
    }

    private static Optional<IntakeRefusal> function(final FunctionReference function, final boolean completePath,
            final SessionSearchPath searchPath, final StructureView structures, final Optional<List<Resolved>> scope) {
        final List<String> schemas;
        if (function.schema().isPresent()) {
            schemas = List.of(function.schema().get());
        } else if (completePath) {
            schemas = searchPath.schemas();
        } else {
            return Optional.empty();
        }
        final List<FunctionArity> arities = new ArrayList<>();
        for (final String schema : schemas) {
            switch (structures.functions(schema, function.name())) {
                case final StructureLookup.Found<List<FunctionArity>> found -> arities.addAll(found.value());
                case StructureLookup.Unknown<List<FunctionArity>> _ -> {
                    return Optional.empty();
                }
                case StructureLookup.Missing<List<FunctionArity>> _ -> {
                    // no function of that name in this schema
                }
            }
        }
        if (arities.isEmpty()) {
            if (function.arguments() == 1 && (mayBeAFieldSelection(function.bareArgument(), scope)
                    || !typeMissing(schemas, function.name(), structures))) {
                return Optional.empty();
            }
            return Optional.of(unknownFunction(function));
        }
        if (function.exactArguments()
                && arities.stream().noneMatch(arity -> arity.accepts(function.arguments()))) {
            return Optional.of(unknownFunction(function));
        }
        return Optional.empty();
    }

    /**
     * A call {@code f(x)} with a bare name selects the field {@code f} of {@code x} when {@code x} is a row of the
     * statement or a column with fields; it certainly does not when {@code x} is a column without fields.
     */
    private static boolean mayBeAFieldSelection(final List<String> argument,
            final Optional<List<Resolved>> scope) {
        if (argument.isEmpty()) {
            return false;
        }
        if (argument.size() > 1 || scope.isEmpty()) {
            return true;
        }
        final String name = argument.getFirst();
        final List<Resolved> having = scope.get().stream().filter(resolved -> resolved.columns().contains(name))
                .toList();
        return having.isEmpty() || scope.get().stream().anyMatch(resolved -> resolved.item().exposedName()
                .equals(name)) || having.stream().anyMatch(resolved -> resolved.compositeColumns().contains(name));
    }

    /** A call with one argument may convert to a type of the function's name. */
    private static boolean typeMissing(final List<String> schemas, final String name,
            final StructureView structures) {
        for (final String schema : schemas) {
            if (!(structures.type(schema, name) instanceof StructureLookup.Missing)) {
                return false;
            }
        }
        return true;
    }

    private static IntakeRefusal unknownTable(final RelationName relation) {
        final String name = relation.schema().map(schema -> schema + "." + relation.name()).orElse(relation.name());
        return new IntakeRefusal(UNKNOWN_TABLE, name, "42P01", ErrorMessage.error("E-DDC-85")
                .message("The relation {{relation}} does not exist.", name)
                .mitigation("Check the relation's name and schema, and the session's search path.").toString());
    }

    private static IntakeRefusal unknownColumn(final String column, final String relation) {
        final ErrorMessage.Draft message = ErrorMessage.error("E-DDC-86").message(relation == null
                ? "The column {{column}} does not exist in the relations of the statement."
                : "The column {{column}} of relation {{relation}} does not exist.",
                relation == null ? new Object[] {column} : new Object[] {column, relation});
        return new IntakeRefusal(UNKNOWN_COLUMN, column, "42703",
                message.mitigation("Check the column's name against the relation's columns.").toString());
    }

    private static IntakeRefusal ambiguousColumn(final String column) {
        return new IntakeRefusal(AMBIGUOUS_COLUMN, column, "42702", ErrorMessage.error("E-DDC-88")
                .message("The column reference {{column}} is ambiguous: several relations of the statement have it.",
                        column)
                .mitigation("Qualify the column with the name or the alias of its relation.").toString());
    }

    private static IntakeRefusal unknownFunction(final FunctionReference function) {
        final String name = function.schema().map(schema -> schema + "." + function.name()).orElse(function.name());
        return new IntakeRefusal(UNKNOWN_FUNCTION, function.name(), "42883", ErrorMessage.error("E-DDC-87")
                .message("No function {{function}} takes {{arguments}} arguments.", name,
                        String.valueOf(function.arguments()))
                .mitigation("Check the function's name, its schema, and its number of arguments.").toString());
    }

    private static IntakeRefusal wrongType(final String column, final ColumnType type, final String source) {
        return new IntakeRefusal(WRONG_TYPE, column, "42804", ErrorMessage.error("E-DDC-91")
                .message("The column {{column}} is of type {{type}}, but the expression is of type {{source}}.",
                        column, type.name(), source)
                .mitigation("Write a value of the column's type, or convert the expression with an explicit CAST.")
                .toString());
    }

    private static IntakeRefusal invalidValue(final String column, final ColumnType type, final String sqlState) {
        return new IntakeRefusal(INVALID_VALUE, column, sqlState, ErrorMessage.error("E-DDC-92")
                .message("The column {{column}} of type {{type}} cannot take the literal written for it.", column,
                        type.name())
                .mitigation("Write the literal in the input syntax of the column's type; the answer does not repeat "
                        + "it.")
                .toString());
    }

    /** A relation of the statement's scope with the schema it was found in and its columns. */
    private record Resolved(ScopeItem item, String schema, Set<String> columns, Set<String> compositeColumns,
            Map<String, ColumnType> types) {
    }

    /** Types the values of a write in its resolved scope, reading the database's assignment rules once. */
    private static final class Values {
        private final List<Resolved> scope;
        private final Set<String> merged;
        private final StructureView structures;
        private StructureLookup<TypeAssignments> assignments;

        Values(final List<Resolved> scope, final Set<String> merged, final StructureView structures) {
            this.scope = scope;
            this.merged = merged;
            this.structures = structures;
        }

        Optional<IntakeRefusal> check(final String column, final ColumnType type, final ValueExpression value) {
            return switch (value) {
                case final ValueExpression.Literal literal -> this.structures.literalRefusal(type, literal.text())
                        .map(sqlState -> invalidValue(column, type, sqlState));
                case final ValueExpression.Typed typed -> assignable(typed.type(), type)
                        ? Optional.empty()
                        : Optional.of(wrongType(column, type, typed.type()));
                case final ValueExpression.ColumnValue reference -> columnType(reference.column())
                        .filter(source -> !assignable(source.qualifiedName(), type))
                        .map(source -> wrongType(column, type, source.qualifiedName()));
                case final ValueExpression.Arithmetic arithmetic -> numeric(arithmetic) && rules()
                        .filter(rules -> !rules.takesSomeNumber(type)).isPresent()
                                ? Optional.of(wrongType(column, type, "a number"))
                                : Optional.empty();
                case ValueExpression.Null _, ValueExpression.Unknown _ -> Optional.empty();
            };
        }

        private boolean assignable(final String source, final ColumnType target) {
            return rules().map(rules -> rules.assignable(source, target)).orElse(true);
        }

        private boolean numeric(final ValueExpression value) {
            return switch (value) {
                case final ValueExpression.Typed typed -> rules().map(rules -> rules.numericTypes()
                        .contains(typed.type())).orElse(false);
                case final ValueExpression.ColumnValue reference -> columnType(reference.column())
                        .filter(type -> type.category() == TypeCategory.NUMERIC).isPresent();
                case final ValueExpression.Arithmetic arithmetic -> arithmetic.operands().stream()
                        .allMatch(this::numeric);
                default -> false;
            };
        }

        private Optional<TypeAssignments> rules() {
            if (this.assignments == null) {
                this.assignments = this.structures.assignments();
            }
            return this.assignments.foundValue();
        }

        /** @return the type of a column the statement names, when exactly one relation of its scope has it */
        private Optional<ColumnType> columnType(final ColumnReference reference) {
            final String name = reference.name();
            final List<Resolved> having;
            if (reference.qualifier().isEmpty()) {
                if (VALUE_FUNCTIONS.contains(name) || this.merged.contains(name)) {
                    return Optional.empty();
                }
                having = this.scope.stream().filter(resolved -> resolved.columns().contains(name)).toList();
            } else {
                having = this.scope.stream().filter(resolved -> qualifies(resolved, reference.qualifier())).toList();
            }
            return having.size() == 1 ? Optional.ofNullable(having.getFirst().types().get(name)) : Optional.empty();
        }
    }
}

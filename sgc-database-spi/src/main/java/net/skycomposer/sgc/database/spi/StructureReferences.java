package net.skycomposer.sgc.database.spi;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The names a write statement uses, as its plugin's grammar resolved them (ADR-178, ADR-208): its target, the columns it
 * writes, the relations of its own scope, the columns and functions it names. A check of the structures refuses only
 * what is certain, so a scope the grammar cannot model is marked as not resolvable, and its column names are not checked.
 *
 * @param resolvable     whether every relation of the statement's own scope is a plain relation, so that an
 *                       unqualified or qualified column name can be resolved against it
 * @param target         the relation the statement writes, with its alias
 * @param targetColumns  the columns the statement writes by name: an {@code INSERT}'s column list, an {@code UPDATE}'s
 *                       targets
 * @param scope          the relations of the statement's own scope, the target included, in their order
 * @param mergedColumns  the columns a join merges by {@code USING}, which are not ambiguous
 * @param columns        the column names of the statement's own scope, without those of its subqueries
 * @param functions      every function the statement calls, in its subqueries too
 * @param assignments    the values it writes to columns of its target, where the grammar can tell them
 * @param subqueries     whether it reads through a subquery or a common table expression, whose names it does not
 *                       list
 */
public record StructureReferences(boolean resolvable, Optional<ScopeItem> target, List<String> targetColumns,
        List<ScopeItem> scope, Set<String> mergedColumns, List<ColumnReference> columns,
        List<FunctionReference> functions, List<Assignment> assignments, boolean subqueries) {

    /** Copies the lists, so the references cannot change. */
    public StructureReferences {
        targetColumns = List.copyOf(targetColumns);
        scope = List.copyOf(scope);
        mergedColumns = Set.copyOf(mergedColumns);
        columns = List.copyOf(columns);
        functions = List.copyOf(functions);
        assignments = List.copyOf(assignments);
    }

    /**
     * @param resolvable    whether the grammar resolves the statement's names
     * @param target        the relation the statement writes
     * @param targetColumns the columns it names in the target
     * @param scope         the relations whose columns its expressions may name
     * @param mergedColumns the columns a join merges
     * @param columns       the columns its expressions name
     * @param functions     the functions it calls
     */
    public StructureReferences(final boolean resolvable, final Optional<ScopeItem> target,
            final List<String> targetColumns, final List<ScopeItem> scope, final Set<String> mergedColumns,
            final List<ColumnReference> columns, final List<FunctionReference> functions) {
        this(resolvable, target, targetColumns, scope, mergedColumns, columns, functions, List.of());
    }

    /**
     * @param resolvable    whether the grammar resolves the statement's names
     * @param target        the relation the statement writes
     * @param targetColumns the columns it names in the target
     * @param scope         the relations whose columns its expressions may name
     * @param mergedColumns the columns a join merges
     * @param columns       the columns its expressions name
     * @param functions     the functions it calls
     * @param assignments   the values it writes to columns of its target
     */
    public StructureReferences(final boolean resolvable, final Optional<ScopeItem> target,
            final List<String> targetColumns, final List<ScopeItem> scope, final Set<String> mergedColumns,
            final List<ColumnReference> columns, final List<FunctionReference> functions,
            final List<Assignment> assignments) {
        this(resolvable, target, targetColumns, scope, mergedColumns, columns, functions, assignments, false);
    }

    /** @return the references of a statement whose names the grammar does not resolve */
    public static StructureReferences none() {
        return new StructureReferences(false, Optional.empty(), List.of(), List.of(), Set.of(), List.of(), List.of());
    }

    /**
     * A value the statement writes to a column of its target.
     *
     * @param column the column
     * @param value  what the grammar knows of the value
     */
    public record Assignment(String column, ValueExpression value) {
    }

    /** What the grammar knows of a value, without the structures. */
    public sealed interface ValueExpression {
        /**
         * A literal without a type, which the database converts with the column's input syntax.
         *
         * @param text the literal's text, without quotes
         */
        record Literal(String text) implements ValueExpression {
        }

        /**
         * An expression of a known type.
         *
         * @param type the type's name with its schema
         */
        record Typed(String type) implements ValueExpression {
        }

        /**
         * A column's value.
         *
         * @param column the column's name
         */
        record ColumnValue(ColumnReference column) implements ValueExpression {
        }

        /**
         * Arithmetic, whose result is a number when all its operands are numbers.
         *
         * @param operands its operands
         */
        record Arithmetic(List<ValueExpression> operands) implements ValueExpression {
            /** Copies the operands. */
            public Arithmetic {
                operands = List.copyOf(operands);
            }
        }

        /** {@code NULL}, which every column type takes. */
        record Null() implements ValueExpression {
        }

        /** An expression the grammar does not type. */
        record Unknown() implements ValueExpression {
        }

        /**
         * A bound parameter, whose value comes with each execution.
         *
         * @param number its number, from 1
         */
        record Parameter(int number) implements ValueExpression {
        }
    }

    /**
     * @param values the values bound to the parameters, in order; a value may be {@code null}
     * @return the references with each bound parameter's value as a literal, so that the checks read it like one; a
     *         parameter without a value stays unknown
     */
    public StructureReferences bound(final List<String> values) {
        return new StructureReferences(this.resolvable, this.target, this.targetColumns, this.scope,
                this.mergedColumns, this.columns, this.functions, this.assignments.stream()
                        .map(assignment -> new Assignment(assignment.column(), bound(assignment.value(), values)))
                        .toList(), this.subqueries);
    }

    private static ValueExpression bound(final ValueExpression value, final List<String> values) {
        return switch (value) {
            case ValueExpression.Parameter(final int number) -> number > values.size()
                    ? new ValueExpression.Unknown()
                    : java.util.Optional.ofNullable(values.get(number - 1))
                            .<ValueExpression>map(ValueExpression.Literal::new).orElseGet(ValueExpression.Null::new);
            case ValueExpression.Arithmetic(final List<ValueExpression> operands) -> new ValueExpression.Arithmetic(
                    operands.stream().map(operand -> bound(operand, values)).toList());
            default -> value;
        };
    }

    /**
     * A relation of a statement's scope.
     *
     * @param relation the relation's name
     * @param alias    its alias, if the statement gives one
     */
    public record ScopeItem(RelationName relation, Optional<String> alias) {
        /** @return the name the statement's columns qualify it with: its alias, or else its own name */
        public String exposedName() {
            return this.alias.orElse(this.relation.name());
        }
    }

    /**
     * A column name.
     *
     * @param qualifier the names before the column, such as an alias, or a schema and a table; empty when unqualified
     * @param name      the column's name
     */
    public record ColumnReference(List<String> qualifier, String name) {
        /** Copies the qualifier. */
        public ColumnReference {
            qualifier = List.copyOf(qualifier);
        }
    }

    /**
     * A function call.
     *
     * @param schema             the function's schema, if the call names one
     * @param name               the function's name
     * @param arguments          the number of its arguments
     * @param exactArguments whether the number of arguments is what the database matches: false with named
     *                       arguments, {@code *}, or an ordered-set aggregate
     * @param bareArgument   the parts of its only argument when that is a bare name, which may make the call a field
     *                       selection; empty otherwise
     */
    public record FunctionReference(Optional<String> schema, String name, int arguments, boolean exactArguments,
            List<String> bareArgument) {
        /** Copies the argument's parts. */
        public FunctionReference {
            bareArgument = List.copyOf(bareArgument);
        }
    }
}

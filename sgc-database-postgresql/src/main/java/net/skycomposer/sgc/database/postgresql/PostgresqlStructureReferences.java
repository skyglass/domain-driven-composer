package net.skycomposer.sgc.database.postgresql;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.ParseTreeWalker;
import org.antlr.v4.runtime.tree.TerminalNode;

import net.skycomposer.sgc.database.postgresql.grammar.PostgresqlStatementBaseListener;
import net.skycomposer.sgc.database.postgresql.grammar.PostgresqlStatementParser;
import net.skycomposer.sgc.database.spi.RelationName;
import net.skycomposer.sgc.database.spi.StructureReferences;
import net.skycomposer.sgc.database.spi.StructureReferences.Assignment;
import net.skycomposer.sgc.database.spi.StructureReferences.ColumnReference;
import net.skycomposer.sgc.database.spi.StructureReferences.FunctionReference;
import net.skycomposer.sgc.database.spi.StructureReferences.ScopeItem;

/**
 * Finds the names a single {@code INSERT}, {@code UPDATE}, or {@code DELETE} uses, for the checks of its structures
 * (ADR-208). It models only plain relations in the statement's own scope: a subquery, a common table expression, a
 * function or a {@code NATURAL} join in the scope, or {@code ON CONFLICT}, leaves the scope unresolved, so that its
 * column names are never judged.
 */
final class PostgresqlStructureReferences {
    /** SQL's special forms that look like function calls but are no functions of the catalog. */
    private static final Set<String> SPECIAL_FORMS = Set.of("coalesce", "nullif", "greatest", "least", "grouping",
            "extract", "overlay", "position", "substring", "trim", "treat", "normalize", "collation", "xmlconcat",
            "xmlelement", "xmlexists", "xmlforest", "xmlparse", "xmlpi", "xmlroot", "xmlserialize", "json",
            "json_array", "json_arrayagg", "json_exists", "json_object", "json_objectagg", "json_query", "json_scalar",
            "json_serialize", "json_table", "json_value", "merge_action", "row", "values");

    private boolean resolvable = true;
    private Optional<ScopeItem> target = Optional.empty();
    private final List<String> targetColumns = new ArrayList<>();
    private final List<ScopeItem> scope = new ArrayList<>();
    private final Set<String> mergedColumns = new HashSet<>();
    private final List<ColumnReference> columns = new ArrayList<>();
    private final List<FunctionReference> functions = new ArrayList<>();
    private final List<Assignment> assignments = new ArrayList<>();
    private final Set<String> commonTableExpressions = new HashSet<>();
    private int queries;
    private boolean subqueries;

    private PostgresqlStructureReferences() {
    }

    /**
     * @param script the parsed request
     * @return the references of its only statement when it is an {@code INSERT}, {@code UPDATE}, or {@code DELETE};
     *         none otherwise
     */
    static StructureReferences of(final PostgresqlStatementParser.ScriptContext script) {
        final List<PostgresqlStatementParser.StatementContext> statements = script.statement();
        if (statements.size() != 1) {
            return StructureReferences.none();
        }
        final PostgresqlStatementParser.StatementContext statement = statements.getFirst();
        final PostgresqlStructureReferences references = new PostgresqlStructureReferences();
        if (statement.insertStatement() != null) {
            references.insert(statement.insertStatement());
        } else if (statement.updateStatement() != null) {
            references.update(statement.updateStatement());
        } else if (statement.deleteStatement() != null) {
            references.delete(statement.deleteStatement());
        } else {
            return StructureReferences.none();
        }
        references.functions(statement);
        final int ownQueries = statement.insertStatement() != null && values(statement.insertStatement().insertSource())
                .isPresent() ? 1 : 0;
        references.subqueries |= references.queries > ownQueries;
        return references.references();
    }

    private StructureReferences references() {
        return new StructureReferences(this.resolvable, this.target, this.targetColumns, this.scope,
                this.mergedColumns, this.columns, this.functions, this.assignments, this.subqueries);
    }

    private void insert(final PostgresqlStatementParser.InsertStatementContext insert) {
        withClause(insert.withClause());
        target(insert.relation(), Optional.ofNullable(insert.identifier()).map(PostgresqlStatementAnalyzer::fold));
        if (insert.columnList() != null) {
            insert.columnList().identifier().forEach(column -> this.targetColumns.add(fold(column)));
            values(insert.insertSource()).ifPresent(rows -> rows.forEach(row -> {
                if (row.expr().size() == this.targetColumns.size()) {
                    for (int index = 0; index < row.expr().size(); index++) {
                        this.assignments.add(new Assignment(this.targetColumns.get(index),
                                PostgresqlValueExpressions.of(row.expr().get(index))));
                    }
                }
            }));
        }
        if (insert.onConflict() != null) {
            this.resolvable = false;
        }
        if (insert.returning() != null) {
            collect(insert.returning());
        }
    }

    private void update(final PostgresqlStatementParser.UpdateStatementContext update) {
        withClause(update.withClause());
        target(update.relation(), alias(update.tableAlias()));
        for (final PostgresqlStatementParser.AssignmentContext assignment : update.assignments().assignment()) {
            if (assignment.columnList() != null) {
                assignment.columnList().identifier().forEach(column -> this.targetColumns.add(fold(column)));
            } else if (assignment.qualifiedName().identifier().size() == 1) {
                final String column = fold(assignment.qualifiedName().identifier().getFirst());
                this.targetColumns.add(column);
                if (assignment.LBRACKET() == null) {
                    this.assignments.add(new Assignment(column, PostgresqlValueExpressions.of(assignment.expr()
                            .getLast())));
                }
            }
            assignment.expr().forEach(this::collect);
        }
        if (update.fromClause() != null) {
            update.fromClause().fromItem().forEach(this::fromItem);
        }
        if (update.expr() != null) {
            collect(update.expr());
        }
        if (update.returning() != null) {
            collect(update.returning());
        }
    }

    /** @return the rows of an insert's source when it is a plain {@code VALUES} list */
    static Optional<List<PostgresqlStatementParser.ExprListContext>> values(
            final PostgresqlStatementParser.InsertSourceContext source) {
        final PostgresqlStatementParser.QueryStatementContext query = source.queryStatement();
        if (query == null || query.withClause() != null) {
            return Optional.empty();
        }
        final PostgresqlStatementParser.QueryExpressionContext expression = query.queryExpression();
        if (expression.queryTerm().size() != 1 || expression.orderBy() != null || !expression.limitClause().isEmpty()
                || expression.queryTerm().getFirst().valuesClause() == null) {
            return Optional.empty();
        }
        return Optional.of(expression.queryTerm().getFirst().valuesClause().exprList());
    }

    private void delete(final PostgresqlStatementParser.DeleteStatementContext delete) {
        withClause(delete.withClause());
        target(delete.relation(), alias(delete.tableAlias()));
        delete.fromItem().forEach(this::fromItem);
        if (delete.expr() != null) {
            collect(delete.expr());
        }
        if (delete.returning() != null) {
            collect(delete.returning());
        }
    }

    private void withClause(final PostgresqlStatementParser.WithClauseContext with) {
        if (with != null) {
            this.subqueries = true;
            with.commonTableExpression().forEach(cte -> this.commonTableExpressions.add(fold(cte.identifier())));
        }
    }

    private Optional<String> alias(final PostgresqlStatementParser.TableAliasContext alias) {
        if (alias == null) {
            return Optional.empty();
        }
        if (alias.columnList() != null) {
            this.resolvable = false;
        }
        return Optional.of(fold(alias.identifier()));
    }

    private void target(final PostgresqlStatementParser.RelationContext relation, final Optional<String> alias) {
        final ScopeItem item = new ScopeItem(relationName(relation), alias);
        this.target = Optional.of(item);
        this.scope.add(item);
    }

    private void fromItem(final PostgresqlStatementParser.FromItemContext item) {
        fromPrimary(item.fromPrimary());
        for (final PostgresqlStatementParser.JoinPartContext join : item.joinPart()) {
            fromPrimary(join.fromPrimary());
            if (join.NATURAL() != null || join.identifier() != null) {
                this.resolvable = false;
            }
            if (join.columnList() != null) {
                join.columnList().identifier().forEach(column -> this.mergedColumns.add(fold(column)));
            }
            if (join.expr() != null) {
                collect(join.expr());
            }
        }
    }

    private void fromPrimary(final PostgresqlStatementParser.FromPrimaryContext primary) {
        if (primary.relation() == null) {
            this.resolvable = false;
            return;
        }
        final RelationName relation = relationName(primary.relation());
        if (relation.schema().isEmpty() && this.commonTableExpressions.contains(relation.name())) {
            this.resolvable = false;
        }
        this.scope.add(new ScopeItem(relation, alias(primary.tableAlias())));
    }

    /** Collects the column names of an expression of the statement's own scope, without those of its subqueries. */
    private void collect(final ParseTree node) {
        if (node instanceof PostgresqlStatementParser.QueryStatementContext) {
            return;
        }
        if (node instanceof final PostgresqlStatementParser.FunctionCallContext call
                && call.functionArguments() != null && keywordArguments(call.functionArguments())) {
            this.resolvable = false;
            return;
        }
        if (node instanceof final PostgresqlStatementParser.PrimaryContext primary && primary.qualifiedName() != null
                && primary.STRING() == null && !fieldSelection(primary)) {
            final List<String> parts = primary.qualifiedName().identifier().stream().map(PostgresqlStructureReferences::fold)
                    .toList();
            this.columns.add(new ColumnReference(parts.subList(0, parts.size() - 1), parts.getLast()));
            return;
        }
        for (int child = 0; child < node.getChildCount(); child++) {
            collect(node.getChild(child));
        }
    }

    private static boolean fieldSelection(final PostgresqlStatementParser.PrimaryContext primary) {
        return primary.getParent() instanceof final PostgresqlStatementParser.ExprTermContext term
                && term.postfix().stream().anyMatch(postfix -> postfix.DOT() != null);
    }

    private void functions(final PostgresqlStatementParser.StatementContext statement) {
        ParseTreeWalker.DEFAULT.walk(new PostgresqlStatementBaseListener() {
            @Override
            public void enterFunctionCall(final PostgresqlStatementParser.FunctionCallContext call) {
                function(call).ifPresent(PostgresqlStructureReferences.this.functions::add);
            }

            @Override
            public void enterQueryStatement(final PostgresqlStatementParser.QueryStatementContext query) {
                PostgresqlStructureReferences.this.queries++;
            }
        }, statement);
    }

    static Optional<FunctionReference> function(final PostgresqlStatementParser.FunctionCallContext call) {
        final List<String> parts = call.functionName().qualifiedName() == null
                ? List.of(call.functionName().getText().toLowerCase(Locale.ROOT))
                : call.functionName().qualifiedName().identifier().stream().map(PostgresqlStructureReferences::fold)
                        .toList();
        if (parts.size() > 2 || parts.size() == 1 && SPECIAL_FORMS.contains(parts.getFirst())) {
            return Optional.empty();
        }
        final Optional<String> schema = parts.size() == 2 ? Optional.of(parts.getFirst()) : Optional.empty();
        final String name = parts.getLast();
        if (call.STAR() != null) {
            return Optional.of(new FunctionReference(schema, name, 0, false, List.of()));
        }
        final PostgresqlStatementParser.FunctionArgumentsContext arguments = call.functionArguments();
        if (arguments == null) {
            return Optional.of(new FunctionReference(schema, name, 0, true, List.of()));
        }
        if (keywordArguments(arguments)) {
            return Optional.empty();
        }
        final boolean named = arguments.functionArgument().stream()
                .anyMatch(argument -> argument.NAMED_ARGUMENT() != null || argument.ASSIGN() != null);
        final int count = arguments.functionArgument().size();
        return Optional.of(new FunctionReference(schema, name, count, !named && call.WITHIN() == null,
                count == 1 ? bare(arguments.functionArgument().getFirst()) : List.of()));
    }

    /** A call of SQL's special syntax, such as {@code extract(year FROM t)} or {@code trim(BOTH 'x' FROM s)}. */
    private static boolean keywordArguments(final PostgresqlStatementParser.FunctionArgumentsContext arguments) {
        return arguments.children.stream().anyMatch(child -> child instanceof final TerminalNode token
                && token.getSymbol().getType() != PostgresqlStatementParser.COMMA)
                || arguments.functionArgument().stream().anyMatch(argument -> argument.BOTH() != null
                        || argument.LEADING() != null || argument.TRAILING() != null);
    }

    private static List<String> bare(final PostgresqlStatementParser.FunctionArgumentContext argument) {
        final PostgresqlStatementParser.ExprContext expr = argument.expr();
        if (expr == null || !expr.exprTail().isEmpty()) {
            return List.of();
        }
        final PostgresqlStatementParser.ExprTermContext term = expr.exprTerm();
        if (term.postfix().isEmpty() && term.primary().qualifiedName() != null && term.primary().STRING() == null
                && term.getChildCount() == 1) {
            return term.primary().qualifiedName().identifier().stream().map(PostgresqlStructureReferences::fold)
                    .toList();
        }
        return List.of();
    }

    private static RelationName relationName(final PostgresqlStatementParser.RelationContext relation) {
        final List<String> parts = relation.qualifiedName().identifier().stream()
                .map(PostgresqlStructureReferences::fold).toList();
        return RelationName.of(parts.size() > 1 ? parts.get(parts.size() - 2) : null, parts.getLast());
    }

    private static String fold(final ParserRuleContext identifier) {
        return PostgresqlStatementAnalyzer.fold((PostgresqlStatementParser.IdentifierContext) identifier);
    }
}

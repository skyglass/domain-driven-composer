package io.github.skyglass.ddc.database.postgresql;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.antlr.v4.runtime.BailErrorStrategy;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.atn.PredictionMode;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.antlr.v4.runtime.tree.ParseTreeWalker;

import io.github.skyglass.ddc.database.postgresql.grammar.PostgresqlStatementBaseListener;
import io.github.skyglass.ddc.database.postgresql.grammar.PostgresqlStatementLexer;
import io.github.skyglass.ddc.database.postgresql.grammar.PostgresqlStatementParser;
import io.github.skyglass.ddc.database.spi.RelationName;
import io.github.skyglass.ddc.database.spi.StatementAnalysis;
import io.github.skyglass.ddc.database.spi.StatementAnalyzer;
import io.github.skyglass.ddc.database.spi.StatementKind;
import io.github.skyglass.ddc.database.spi.StatementTooComplexException;
import io.github.skyglass.ddc.database.spi.StructureReferences;

/**
 * Analyzes PostgreSQL statements with the plugin's own grammar ({@code PostgresqlStatement.g4}, ADR-178): their kind
 * and every relation they name, with names folded as PostgreSQL folds them. A statement the grammar does not cover is
 * {@link StatementKind#UNRECOGNIZED}. It parses with the fast SLL prediction first and falls back to full LL only when
 * SLL fails, as ANTLR recommends.
 */
public final class PostgresqlStatementAnalyzer implements StatementAnalyzer {
    /** The order in which the kinds of several statements in one request decide its kind: the last one wins. */
    private static final List<StatementKind> STRENGTH = List.of(StatementKind.SESSION, StatementKind.READ,
            StatementKind.WRITE, StatementKind.DDL, StatementKind.UNRECOGNIZED);

    @Override
    public String name() {
        return "postgresql";
    }

    // [impl -> dsn~postgresql-grammar-behind-a-statement-analyzer~1]
    @Override
    public StatementAnalysis analyze(final String sql) {
        return analyze(sql, Integer.MAX_VALUE);
    }

    // [impl -> dsn~statement-nesting-limit-before-parsing~1]
    @Override
    public StatementAnalysis analyze(final String sql, final int maxDepth) {
        try {
            final CommonTokenStream tokens = tokens(sql);
            final int depth = depth(tokens.getTokens(), maxDepth);
            if (depth > maxDepth) {
                throw new StatementTooComplexException(depth, maxDepth);
            }
            final PostgresqlStatementParser.ScriptContext script = parse(tokens);
            final Collector collector = new Collector();
            ParseTreeWalker.DEFAULT.walk(collector, script);
            return collector.analysis(collector.kind == StatementKind.WRITE ? PostgresqlStructureReferences.of(script)
                    : StructureReferences.none());
        } catch (final ParseCancellationException _) {
            return StatementAnalysis.unrecognized();
        }
    }

    private static CommonTokenStream tokens(final String sql) {
        final PostgresqlStatementLexer lexer = new PostgresqlStatementLexer(CharStreams.fromString(sql));
        lexer.removeErrorListeners();
        lexer.addErrorListener(FailingErrorListener.INSTANCE);
        final CommonTokenStream tokens = new CommonTokenStream(lexer);
        tokens.fill();
        return tokens;
    }

    /**
     * Counts the nesting of brackets and {@code CASE} expressions without recursion, and stops one level past the limit.
     *
     * @param tokens   the statement's tokens
     * @param maxDepth the limit
     * @return the deepest nesting, at most one past the limit
     */
    static int depth(final List<Token> tokens, final int maxDepth) {
        int depth = 0;
        int deepest = 0;
        for (final Token token : tokens) {
            switch (token.getType()) {
                case PostgresqlStatementLexer.LPAREN, PostgresqlStatementLexer.LBRACKET, PostgresqlStatementLexer.CASE ->
                    deepest = Math.max(deepest, ++depth);
                case PostgresqlStatementLexer.RPAREN, PostgresqlStatementLexer.RBRACKET, PostgresqlStatementLexer.END ->
                    depth = Math.max(0, depth - 1);
                default -> {
                    // other tokens do not nest
                }
            }
            if (deepest > maxDepth) {
                return deepest;
            }
        }
        return deepest;
    }

    private static PostgresqlStatementParser.ScriptContext parse(final CommonTokenStream tokens) {
        final PostgresqlStatementParser parser = new PostgresqlStatementParser(tokens);
        parser.removeErrorListeners();
        parser.setErrorHandler(new BailErrorStrategy());
        parser.getInterpreter().setPredictionMode(PredictionMode.SLL);
        try {
            return parser.script();
        } catch (final ParseCancellationException _) {
            tokens.seek(0);
            parser.reset();
            parser.getInterpreter().setPredictionMode(PredictionMode.LL);
            return parser.script();
        }
    }

    static String fold(final PostgresqlStatementParser.IdentifierContext identifier) {
        if (identifier.QUOTED_IDENTIFIER() != null) {
            final String quoted = identifier.getText();
            return quoted.substring(1, quoted.length() - 1).replace("\"\"", "\"");
        }
        return identifier.getText().toLowerCase(Locale.ROOT);
    }

    /** Ends the parse at the first character the lexer cannot read, such as an unterminated string. */
    private static final class FailingErrorListener extends BaseErrorListener {
        static final FailingErrorListener INSTANCE = new FailingErrorListener();

        @Override
        public void syntaxError(final Recognizer<?, ?> recognizer, final Object offendingSymbol, final int line,
                final int position, final String message, final RecognitionException exception) {
            throw new ParseCancellationException(message, exception);
        }
    }

    /** Collects the kind of each statement and every relation, without the names of common table expressions. */
    private static final class Collector extends PostgresqlStatementBaseListener {
        private final Set<RelationName> relations = new HashSet<>();
        private final Set<String> commonTableExpressions = new HashSet<>();
        private StatementKind kind = StatementKind.SESSION;
        private boolean writes;
        private boolean changesStructure;

        @Override
        public void enterStatement(final PostgresqlStatementParser.StatementContext statement) {
            this.writes = false;
            this.changesStructure = false;
        }

        @Override
        public void exitStatement(final PostgresqlStatementParser.StatementContext statement) {
            final StatementKind statementKind;
            if (statement.sessionStatement() != null) {
                statementKind = StatementKind.SESSION;
            } else if (this.changesStructure) {
                statementKind = StatementKind.DDL;
            } else if (this.writes) {
                statementKind = StatementKind.WRITE;
            } else {
                statementKind = StatementKind.READ;
            }
            this.kind = List.of(this.kind, statementKind).stream().max(Comparator.comparingInt(STRENGTH::indexOf))
                    .orElseThrow();
        }

        @Override
        public void enterInsertStatement(final PostgresqlStatementParser.InsertStatementContext insert) {
            this.writes = true;
        }

        @Override
        public void enterUpdateStatement(final PostgresqlStatementParser.UpdateStatementContext update) {
            this.writes = true;
        }

        @Override
        public void enterDeleteStatement(final PostgresqlStatementParser.DeleteStatementContext delete) {
            this.writes = true;
        }

        @Override
        public void enterMergeStatement(final PostgresqlStatementParser.MergeStatementContext merge) {
            this.writes = true;
        }

        @Override
        public void enterLockingClause(final PostgresqlStatementParser.LockingClauseContext locking) {
            this.writes = true;
        }

        @Override
        public void enterCopyDirection(final PostgresqlStatementParser.CopyDirectionContext direction) {
            this.writes |= direction.FROM() != null;
        }

        @Override
        public void enterIntoClause(final PostgresqlStatementParser.IntoClauseContext into) {
            this.changesStructure = true;
        }

        @Override
        public void enterTruncateStatement(final PostgresqlStatementParser.TruncateStatementContext truncate) {
            this.changesStructure = true;
        }

        @Override
        public void enterCreateTableStatement(final PostgresqlStatementParser.CreateTableStatementContext create) {
            this.changesStructure = true;
        }

        @Override
        public void enterCreateViewStatement(final PostgresqlStatementParser.CreateViewStatementContext create) {
            this.changesStructure = true;
        }

        @Override
        public void enterCreateIndexStatement(final PostgresqlStatementParser.CreateIndexStatementContext create) {
            this.changesStructure = true;
        }

        @Override
        public void enterCreateSequenceStatement(
                final PostgresqlStatementParser.CreateSequenceStatementContext create) {
            this.changesStructure = true;
        }

        @Override
        public void enterAlterStatement(final PostgresqlStatementParser.AlterStatementContext alter) {
            this.changesStructure = true;
        }

        @Override
        public void enterDropStatement(final PostgresqlStatementParser.DropStatementContext drop) {
            this.changesStructure = true;
        }

        @Override
        public void enterCommonTableExpression(
                final PostgresqlStatementParser.CommonTableExpressionContext commonTableExpression) {
            this.commonTableExpressions.add(fold(commonTableExpression.identifier()));
        }

        @Override
        public void enterRelation(final PostgresqlStatementParser.RelationContext relation) {
            final List<String> parts = relation.qualifiedName().identifier().stream()
                    .map(PostgresqlStatementAnalyzer::fold).toList();
            final String name = parts.getLast();
            final String schema = parts.size() > 1 ? parts.get(parts.size() - 2) : null;
            this.relations.add(RelationName.of(schema, name));
        }

        StatementAnalysis analysis(final StructureReferences references) {
            return new StatementAnalysis(this.kind,
                    this.relations.stream().filter(relation -> relation.schema().isPresent()
                            || !this.commonTableExpressions.contains(relation.name())).collect(Collectors.toSet()),
                    references);
        }
    }
}

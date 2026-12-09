package io.github.skyglass.ddc.gateway.intake.internal.adapter.antlr;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.gateway.intake.application.port.GatewayStatementParser;
import io.github.skyglass.ddc.gateway.intake.domain.GatewayStatement;
import io.github.skyglass.ddc.gateway.intake.internal.adapter.antlr.grammar.GatewayStatementsLexer;
import io.github.skyglass.ddc.gateway.intake.internal.adapter.antlr.grammar.GatewayStatementsParser;

/**
 * The gateway's own grammar, {@code GatewayStatements.g4}, outside any database plugin (ADR-66): a statement that does
 * not start with {@code CREATE}, {@code DROP}, or {@code SHOW} followed by {@code GATEWAY} is not parsed at all, so
 * the client's own SQL costs one pattern match.
 */
@SecondaryAdapter
@Component
class AntlrGatewayStatementParser implements GatewayStatementParser {
    private static final Pattern GATEWAY_STATEMENT = Pattern.compile("(?:CREATE|DROP|SHOW)\\s++GATEWAY\\b",
            Pattern.CASE_INSENSITIVE);

    @Override
    public boolean mayBeGatewayStatement(final String statement) {
        return GATEWAY_STATEMENT.matcher(statement).region(start(statement), statement.length()).lookingAt();
    }

    /** @return the position of the statement's first word, after its leading spaces and comments */
    private static int start(final String statement) {
        int position = 0;
        while (position < statement.length()) {
            final int next;
            if (Character.isWhitespace(statement.charAt(position))) {
                next = position + 1;
            } else if (statement.startsWith("--", position)) {
                next = after(statement, "\n", position + 2);
            } else if (statement.startsWith("/*", position)) {
                next = after(statement, "*/", position + 2);
            } else {
                return position;
            }
            position = next;
        }
        return position;
    }

    private static int after(final String statement, final String end, final int from) {
        final int found = statement.indexOf(end, from);
        return found < 0 ? statement.length() : found + end.length();
    }

    // [impl -> dsn~antlr-grammar-for-extension-statements~1]
    @Override
    public Optional<GatewayStatement> parse(final String statement) {
        if (!mayBeGatewayStatement(statement)) {
            return Optional.empty();
        }
        final GatewayStatementsLexer lexer = new GatewayStatementsLexer(CharStreams.fromString(statement));
        final GatewayStatementsParser parser = new GatewayStatementsParser(new CommonTokenStream(lexer));
        final GatewayStatementsParser.StatementContext parsed;
        lexer.removeErrorListeners();
        lexer.addErrorListener(Failing.INSTANCE);
        parser.removeErrorListeners();
        parser.addErrorListener(Failing.INSTANCE);
        try {
            parsed = parser.statement();
        } catch (final ParseCancellationException _) {
            return Optional.empty();
        }
        if (parsed.createSchema() != null) {
            final var create = parsed.createSchema();
            return Optional.of(new GatewayStatement.Declare(name(create.schema),
                    Optional.ofNullable(create.database).map(AntlrGatewayStatementParser::name),
                    Optional.ofNullable(create.reference).map(AntlrGatewayStatementParser::name)));
        }
        if (parsed.dropSchema() != null) {
            return Optional.of(new GatewayStatement.EndDeclaration(name(parsed.dropSchema().schema)));
        }
        return Optional.of(new GatewayStatement.ListDeclarations());
    }

    /** A name as SQL folds it: lower case unless quoted, and a doubled quote inside quotes is one quote. */
    private static String name(final GatewayStatementsParser.NameContext name) {
        if (name.QUOTED_IDENTIFIER() != null) {
            final String quoted = name.QUOTED_IDENTIFIER().getText();
            return quoted.substring(1, quoted.length() - 1).replace("\"\"", "\"");
        }
        return name.IDENTIFIER().getText().toLowerCase(Locale.ROOT);
    }

    /** Stops at the first syntax error: such a statement is not the gateway's, and the database answers it. */
    private static final class Failing extends BaseErrorListener {
        static final Failing INSTANCE = new Failing();

        @Override
        public void syntaxError(final Recognizer<?, ?> recognizer, final Object offendingSymbol, final int line,
                final int position, final String message, final RecognitionException cause) {
            throw new ParseCancellationException(message, cause);
        }
    }
}

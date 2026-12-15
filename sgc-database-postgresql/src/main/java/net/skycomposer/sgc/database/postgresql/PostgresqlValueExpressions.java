package net.skycomposer.sgc.database.postgresql;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import net.skycomposer.sgc.database.postgresql.grammar.PostgresqlStatementParser;
import net.skycomposer.sgc.database.spi.StructureReferences.ColumnReference;
import net.skycomposer.sgc.database.spi.StructureReferences.ValueExpression;

/**
 * Types the value of an expression a write assigns to a column, as far as PostgreSQL's rules decide it without the
 * structures: literals, typed literals, casts, arithmetic, concatenation, column names, and bound parameters (ADR-208).
 * Everything else is
 * unknown, and no check judges it.
 */
final class PostgresqlValueExpressions {
    private static final String CATALOG = "pg_catalog.";
    private static final String NUMERIC = "numeric";
    private static final String VARCHAR = "varchar";
    private static final String BPCHAR = "bpchar";
    private static final String FLOAT4 = "float4";
    private static final String FLOAT8 = "float8";
    private static final String INTERVAL = "interval";
    private static final Set<String> CHARACTER = Set.of("character", "char");
    private static final Set<String> TIMES = Set.of("timestamp", "time");
    private static final Set<String> ARITHMETIC = Set.of("+", "-", "*", "/", "%");
    private static final Set<String> STRINGS = Set.of(CATALOG + "text", CATALOG + VARCHAR, CATALOG + BPCHAR);
    private static final Map<String, String> TYPES = Map.ofEntries(Map.entry("int", "int4"),
            Map.entry("integer", "int4"), Map.entry("int4", "int4"), Map.entry("smallint", "int2"),
            Map.entry("int2", "int2"), Map.entry("bigint", "int8"), Map.entry("int8", "int8"),
            Map.entry(NUMERIC, NUMERIC), Map.entry("decimal", NUMERIC), Map.entry("real", FLOAT4),
            Map.entry(FLOAT4, FLOAT4), Map.entry(FLOAT8, FLOAT8), Map.entry("boolean", "bool"),
            Map.entry("bool", "bool"), Map.entry("text", "text"), Map.entry(VARCHAR, VARCHAR),
            Map.entry(BPCHAR, BPCHAR), Map.entry("date", "date"), Map.entry("timestamptz", "timestamptz"),
            Map.entry("timetz", "timetz"), Map.entry(INTERVAL, INTERVAL), Map.entry("uuid", "uuid"),
            Map.entry("json", "json"), Map.entry("jsonb", "jsonb"), Map.entry("bytea", "bytea"),
            Map.entry("money", "money"));

    private PostgresqlValueExpressions() {
    }

    /**
     * @param expr an expression
     * @return what PostgreSQL's rules say of its value without the structures
     */
    static ValueExpression of(final PostgresqlStatementParser.ExprContext expr) {
        final List<PostgresqlStatementParser.ExprTermContext> terms = new ArrayList<>();
        terms.add(expr.exprTerm());
        final List<String> operators = new ArrayList<>();
        for (final PostgresqlStatementParser.ExprTailContext tail : expr.exprTail()) {
            if (tail.exprTerm().size() != 1 || tail.getChildCount() != 2) {
                return unknown();
            }
            operators.add(tail.getChild(0).getText());
            terms.add(tail.exprTerm().getFirst());
        }
        final List<ValueExpression> values = terms.stream().map(PostgresqlValueExpressions::term).toList();
        if (operators.isEmpty()) {
            return values.getFirst();
        }
        if (operators.stream().allMatch(ARITHMETIC::contains)) {
            return new ValueExpression.Arithmetic(values);
        }
        if (operators.stream().allMatch("||"::equals) && values.stream().allMatch(PostgresqlValueExpressions::string)) {
            return new ValueExpression.Typed(CATALOG + "text");
        }
        return unknown();
    }

    private static boolean string(final ValueExpression value) {
        return value instanceof ValueExpression.Literal
                || value instanceof final ValueExpression.Typed typed && STRINGS.contains(typed.type());
    }

    private static ValueExpression term(final PostgresqlStatementParser.ExprTermContext term) {
        final int prefixes = term.getChildCount() - 1 - term.postfix().size();
        if (prefixes > 0) {
            final boolean sign = prefixes == 1 && term.postfix().isEmpty() && term.getChild(0).getText().matches("[+-]");
            return sign ? new ValueExpression.Arithmetic(List.of(primary(term.primary()))) : unknown();
        }
        if (term.postfix().isEmpty()) {
            return primary(term.primary());
        }
        final PostgresqlStatementParser.PostfixContext last = term.postfix().getLast();
        return last.typeName() != null ? type(last.typeName()) : unknown();
    }

    private static ValueExpression primary(final PostgresqlStatementParser.PrimaryContext primary) {
        if (primary.literal() != null) {
            return literal(primary.literal());
        }
        if (primary.PARAM() != null) {
            return new ValueExpression.Parameter(Integer.parseInt(primary.PARAM().getText().substring(1)));
        }
        if (primary.CAST() != null) {
            return type(primary.typeName());
        }
        if (primary.INTERVAL() != null) {
            return new ValueExpression.Typed(CATALOG + INTERVAL);
        }
        if (primary.qualifiedName() != null && primary.STRING() != null) {
            return typeNamed(parts(primary.qualifiedName()), false);
        }
        if (primary.qualifiedName() != null) {
            final List<String> parts = parts(primary.qualifiedName());
            return new ValueExpression.ColumnValue(new ColumnReference(parts.subList(0, parts.size() - 1),
                    parts.getLast()));
        }
        if (primary.LPAREN() != null && primary.exprList() != null && primary.exprList().expr().size() == 1
                && primary.getChildCount() == 3) {
            return of(primary.exprList().expr().getFirst());
        }
        return unknown();
    }

    private static ValueExpression literal(final PostgresqlStatementParser.LiteralContext literal) {
        if (literal.NULL() != null) {
            return new ValueExpression.Null();
        }
        if (literal.TRUE() != null || literal.FALSE() != null) {
            return new ValueExpression.Typed(CATALOG + "bool");
        }
        if (literal.NUMBER() != null) {
            return new ValueExpression.Typed(CATALOG + number(literal.NUMBER().getText()));
        }
        final String text = literal.STRING().getText();
        return text.startsWith("'") ? new ValueExpression.Literal(text.substring(1, text.length() - 1)
                .replace("''", "'")) : unknown();
    }

    private static String number(final String text) {
        final String digits = text.replace("_", "");
        if (!digits.matches("\\d+")) {
            return NUMERIC;
        }
        final BigInteger value = new BigInteger(digits);
        if (value.bitLength() < Integer.SIZE) {
            return "int4";
        }
        return value.bitLength() < Long.SIZE ? "int8" : NUMERIC;
    }

    private static ValueExpression type(final PostgresqlStatementParser.TypeNameContext type) {
        if (!type.LBRACKET().isEmpty()) {
            return unknown();
        }
        final List<String> parts = parts(type.qualifiedName());
        final String name = parts.getLast();
        final boolean single = parts.size() == 1;
        if (type.PRECISION() != null || type.VARYING() != null || type.WITH() != null || type.WITHOUT() != null) {
            return single ? severalWords(type, name) : unknown();
        }
        if (single && CHARACTER.contains(name)) {
            return typed(BPCHAR);
        }
        if (single && TIMES.contains(name)) {
            return typed(name);
        }
        if (single && name.equals("float")) {
            return type.exprList() == null ? typed(FLOAT8) : unknown();
        }
        return typeNamed(parts, type.exprList() != null);
    }

    /** The SQL standard's types of several words: double precision, character varying, time with(out) time zone. */
    private static ValueExpression severalWords(final PostgresqlStatementParser.TypeNameContext type,
            final String name) {
        if (type.PRECISION() != null) {
            return name.equals("double") ? typed(FLOAT8) : unknown();
        }
        if (type.VARYING() != null) {
            return CHARACTER.contains(name) ? typed(VARCHAR) : unknown();
        }
        if (!TIMES.contains(name)) {
            return unknown();
        }
        final String zone = type.WITH() != null ? "tz" : "";
        return typed(name + zone);
    }

    private static ValueExpression typed(final String name) {
        return new ValueExpression.Typed(CATALOG + name);
    }

    private static ValueExpression typeNamed(final List<String> parts, final boolean modified) {
        final String name = parts.getLast();
        final boolean catalog = parts.size() == 1 || parts.size() == 2 && parts.getFirst().equals("pg_catalog");
        return Optional.ofNullable(catalog ? TYPES.get(name) : null)
                .filter(type -> !modified || List.of(NUMERIC, VARCHAR, BPCHAR).contains(type))
                .<ValueExpression>map(type -> new ValueExpression.Typed(CATALOG + type)).orElseGet(
                        PostgresqlValueExpressions::unknown);
    }

    private static List<String> parts(final PostgresqlStatementParser.QualifiedNameContext name) {
        return name.identifier().stream().map(PostgresqlStatementAnalyzer::fold).toList();
    }

    private static ValueExpression unknown() {
        return new ValueExpression.Unknown();
    }
}

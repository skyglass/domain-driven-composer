package io.github.skyglass.ddc.database.postgresql;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.ResultRows;
import io.github.skyglass.ddc.database.spi.StatementResult;
import io.github.skyglass.ddc.database.spi.StructureCatalog;

/**
 * Reads PostgreSQL's catalog for the checks of writes before they are buffered (ADR-208). The catalog login needs no
 * data rights: {@code pg_catalog} is readable by every role (ADR-206).
 */
final class PostgresqlStructureCatalog implements StructureCatalog {
    private static final int FETCH = 1000;
    private static final String SCHEMA = "SELECT 1 FROM pg_catalog.pg_namespace WHERE nspname = ?";
    private static final String MAY_WRITE = """
            SELECT 1 FROM pg_catalog.pg_namespace n
            WHERE n.nspname = ? AND EXISTS (SELECT 1 FROM pg_catalog.pg_roles r WHERE r.rolname = ?)
                AND pg_catalog.has_schema_privilege(?, n.oid, 'USAGE')
                AND NOT EXISTS (SELECT 1 FROM pg_catalog.pg_class c
                    WHERE c.relnamespace = n.oid AND c.relkind IN ('r', 'p')
                        AND NOT (pg_catalog.has_table_privilege(?, c.oid, 'INSERT')
                            AND pg_catalog.has_table_privilege(?, c.oid, 'UPDATE')
                            AND pg_catalog.has_table_privilege(?, c.oid, 'DELETE')))""";
    private static final String COLUMNS = """
            SELECT a.attname, t.typtype IN ('c', 'd'), bn.nspname, b.typname, b.typcategory, b.typtype,
                CASE WHEN t.typtype = 'd' THEN t.typtypmod ELSE a.atttypmod END
            FROM pg_catalog.pg_class c
            JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
            LEFT JOIN pg_catalog.pg_attribute a ON a.attrelid = c.oid AND a.attnum > 0 AND NOT a.attisdropped
            LEFT JOIN pg_catalog.pg_type t ON t.oid = a.atttypid
            LEFT JOIN pg_catalog.pg_type b ON b.oid = CASE WHEN t.typtype = 'd' THEN t.typbasetype ELSE t.oid END
            LEFT JOIN pg_catalog.pg_namespace bn ON bn.oid = b.typnamespace
            WHERE n.nspname = ? AND c.relname = ? AND c.relkind IN ('r', 'p', 'v', 'm', 'f')""";
    private static final String CASTS = """
            SELECT sn.nspname || '.' || s.typname, tn.nspname || '.' || t.typname FROM pg_catalog.pg_cast c
            JOIN pg_catalog.pg_type s ON s.oid = c.castsource JOIN pg_catalog.pg_namespace sn ON sn.oid = s.typnamespace
            JOIN pg_catalog.pg_type t ON t.oid = c.casttarget JOIN pg_catalog.pg_namespace tn ON tn.oid = t.typnamespace
            WHERE c.castcontext IN ('a', 'i')""";
    private static final String NUMERIC_TYPES = """
            SELECT n.nspname || '.' || t.typname FROM pg_catalog.pg_type t
            JOIN pg_catalog.pg_namespace n ON n.oid = t.typnamespace
            WHERE t.typcategory = 'N' AND t.typtype = 'b'""";
    private static final int VARIABLE_LENGTH_HEADER = 4;
    private static final String FUNCTIONS = """
            SELECT p.pronargs, p.pronargdefaults, p.provariadic <> 0 FROM pg_catalog.pg_proc p
            JOIN pg_catalog.pg_namespace n ON n.oid = p.pronamespace
            WHERE n.nspname = ? AND p.proname = ?""";
    private static final String TYPE = """
            SELECT 1 FROM pg_catalog.pg_type t JOIN pg_catalog.pg_namespace n ON n.oid = t.typnamespace
            WHERE n.nspname = ? AND t.typname = ?""";

    // [impl -> dsn~intake-refuses-only-what-the-database-certainly-refuses~1]
    @Override
    public boolean schemaExists(final ProviderSession session, final String schema) throws ProviderException {
        return !rows(session, SCHEMA, List.of(schema)).isEmpty();
    }

    @Override
    public boolean mayWrite(final ProviderSession session, final String role, final String schema)
            throws ProviderException {
        return !rows(session, MAY_WRITE, List.of(schema, role, role, role, role, role)).isEmpty();
    }

    @Override
    public Optional<RelationStructure> relation(final ProviderSession session, final String schema, final String name)
            throws ProviderException {
        final List<List<Object>> rows = rows(session, COLUMNS, List.of(schema, name));
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        final Set<String> columns = new HashSet<>();
        final Set<String> composite = new HashSet<>();
        final Map<String, ColumnType> types = new HashMap<>();
        for (final List<Object> row : rows) {
            if (row.getFirst() != null) {
                final String column = row.getFirst().toString();
                columns.add(column);
                if (Boolean.TRUE.equals(row.get(1))) {
                    composite.add(column);
                }
                columnType(row).ifPresent(type -> types.put(column, type));
            }
        }
        return Optional.of(new RelationStructure(schema, name, columns, composite, types));
    }

    @Override
    public List<FunctionArity> functions(final ProviderSession session, final String schema, final String name)
            throws ProviderException {
        final List<FunctionArity> arities = new ArrayList<>();
        for (final List<Object> row : rows(session, FUNCTIONS, List.of(schema, name))) {
            arities.add(new FunctionArity(((Number) row.get(0)).intValue(), ((Number) row.get(1)).intValue(),
                    Boolean.TRUE.equals(row.get(2))));
        }
        return arities;
    }

    @Override
    public boolean typeExists(final ProviderSession session, final String schema, final String name)
            throws ProviderException {
        return !rows(session, TYPE, List.of(schema, name)).isEmpty();
    }

    /** @return the column's type, or empty for a domain over a domain, whose casts the catalog does not list */
    private static Optional<ColumnType> columnType(final List<Object> row) {
        if (row.get(3) == null || "d".equals(String.valueOf(row.get(5)))) {
            return Optional.empty();
        }
        final String name = row.get(3).toString();
        final int modifier = row.get(6) == null ? -1 : ((Number) row.get(6)).intValue();
        final OptionalInt length = List.of("varchar", "bpchar").contains(name) && modifier >= VARIABLE_LENGTH_HEADER
                ? OptionalInt.of(modifier - VARIABLE_LENGTH_HEADER)
                : OptionalInt.empty();
        return Optional.of(new ColumnType(row.get(2).toString(), name, category(String.valueOf(row.get(4))), length));
    }

    private static TypeCategory category(final String category) {
        return switch (category) {
            case "N" -> TypeCategory.NUMERIC;
            case "S" -> TypeCategory.STRING;
            case "B" -> TypeCategory.BOOLEAN;
            case "D", "T" -> TypeCategory.DATETIME;
            default -> TypeCategory.OTHER;
        };
    }

    // [impl -> dsn~intake-refuses-only-what-the-database-certainly-refuses~1]
    @Override
    public Optional<TypeAssignments> assignments(final ProviderSession session) throws ProviderException {
        final Set<TypeAssignments.Cast> casts = rows(session, CASTS, List.of()).stream()
                .map(row -> new TypeAssignments.Cast(row.get(0).toString(), row.get(1).toString()))
                .collect(Collectors.toSet());
        final Set<String> numbers = rows(session, NUMERIC_TYPES, List.of()).stream()
                .map(row -> row.getFirst().toString()).collect(Collectors.toSet());
        return Optional.of(new TypeAssignments(casts, numbers));
    }

    @Override
    public Optional<String> literalRefusal(final ColumnType column, final String literal) {
        return PostgresqlLiteralSyntax.refusal(column, literal);
    }

    private static List<List<Object>> rows(final ProviderSession session, final String sql,
            final List<Object> parameters) throws ProviderException {
        try (ProviderSession.PreparedStatement statement = session.prepare(sql)) {
            if (!(statement.execute(parameters) instanceof StatementResult.Rows(final ResultRows result))) {
                return List.of();
            }
            try (ResultRows rows = result) {
                final List<List<Object>> all = new ArrayList<>();
                List<List<Object>> batch = rows.fetch(FETCH);
                while (!batch.isEmpty()) {
                    all.addAll(batch);
                    batch = rows.fetch(FETCH);
                }
                return all;
            }
        }
    }
}

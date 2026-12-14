package io.github.skyglass.ddc.database.postgresql;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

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
    private static final String COLUMNS = """
            SELECT a.attname, t.typtype IN ('c', 'd') FROM pg_catalog.pg_class c
            JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
            LEFT JOIN pg_catalog.pg_attribute a ON a.attrelid = c.oid AND a.attnum > 0 AND NOT a.attisdropped
            LEFT JOIN pg_catalog.pg_type t ON t.oid = a.atttypid
            WHERE n.nspname = ? AND c.relname = ? AND c.relkind IN ('r', 'p', 'v', 'm', 'f')""";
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
    public Optional<RelationStructure> relation(final ProviderSession session, final String schema, final String name)
            throws ProviderException {
        final List<List<Object>> rows = rows(session, COLUMNS, List.of(schema, name));
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        final Set<String> columns = new HashSet<>();
        final Set<String> composite = new HashSet<>();
        for (final List<Object> row : rows) {
            if (row.getFirst() != null) {
                columns.add(row.getFirst().toString());
                if (Boolean.TRUE.equals(row.get(1))) {
                    composite.add(row.getFirst().toString());
                }
            }
        }
        return Optional.of(new RelationStructure(schema, name, columns, composite));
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

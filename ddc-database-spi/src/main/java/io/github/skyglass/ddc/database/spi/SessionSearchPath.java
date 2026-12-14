package io.github.skyglass.ddc.database.spi;

import java.util.List;

/**
 * Where a session finds an unqualified name: its schema and the schemas of its search path, the implicit ones included,
 * as PostgreSQL's {@code current_schemas(true)} answers them.
 *
 * @param schema  the session's schema, the first schema of its path that exists
 * @param schemas every schema the session searches, in order
 */
public record SessionSearchPath(String schema, List<String> schemas) {

    /** Copies the schemas. */
    public SessionSearchPath {
        schemas = List.copyOf(schemas);
    }

    /**
     * @param schema the session's schema
     * @return a path of only that schema, for a session whose full path is not known
     */
    public static SessionSearchPath of(final String schema) {
        return new SessionSearchPath(schema, List.of(schema));
    }

    /** @return whether the session has temporary relations, which may hide others of the same name */
    public boolean temporary() {
        return this.schemas.stream().anyMatch(schema -> schema.startsWith("pg_temp"));
    }
}

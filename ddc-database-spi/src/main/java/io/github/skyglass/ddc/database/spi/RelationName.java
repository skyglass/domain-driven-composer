package io.github.skyglass.ddc.database.spi;

import java.util.Optional;

/**
 * A relation a statement names, as the database folds it: unquoted names in the database's case, quoted names exactly.
 *
 * @param schema the schema it names, empty for a name without a schema
 * @param name   the relation's name
 */
public record RelationName(Optional<String> schema, String name) {

    /**
     * @param schema the schema, or {@code null} for a name without a schema
     * @param name   the relation's name
     * @return the relation name
     */
    public static RelationName of(final String schema, final String name) {
        return new RelationName(Optional.ofNullable(schema), name);
    }
}

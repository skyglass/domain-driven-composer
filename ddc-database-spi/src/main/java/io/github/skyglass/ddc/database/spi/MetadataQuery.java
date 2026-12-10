package io.github.skyglass.ddc.database.spi;

import java.util.List;

/**
 * A question about the database's structure, answered as rows in the layout of {@code java.sql.DatabaseMetaData}, so
 * that a JDBC driver passes them on unchanged. A pattern uses {@code %} and {@code _}; {@code null} means any.
 */
public sealed interface MetadataQuery {
    /** The schemas. @param catalog the catalog, or {@code null} @param schemaPattern the schemas' pattern */
    record Schemas(String catalog, String schemaPattern) implements MetadataQuery {
    }

    /**
     * The tables.
     *
     * @param catalog       the catalog, or {@code null}
     * @param schemaPattern the schemas' pattern
     * @param tablePattern  the tables' pattern
     * @param types         the table types, such as {@code TABLE} or {@code VIEW}; empty for any
     */
    record Tables(String catalog, String schemaPattern, String tablePattern, List<String> types)
            implements MetadataQuery {
        /** Keeps its own copy of the types. */
        public Tables {
            types = List.copyOf(types);
        }
    }

    /**
     * The columns.
     *
     * @param catalog       the catalog, or {@code null}
     * @param schemaPattern the schemas' pattern
     * @param tablePattern  the tables' pattern
     * @param columnPattern the columns' pattern
     */
    record Columns(String catalog, String schemaPattern, String tablePattern, String columnPattern)
            implements MetadataQuery {
    }

    /**
     * A table's primary key.
     *
     * @param catalog the catalog, or {@code null}
     * @param schema  the table's schema
     * @param table   the table
     */
    record PrimaryKeys(String catalog, String schema, String table) implements MetadataQuery {
    }

    /** The database's types. */
    record Types() implements MetadataQuery {
    }
}

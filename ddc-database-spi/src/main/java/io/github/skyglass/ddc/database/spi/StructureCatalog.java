package io.github.skyglass.ddc.database.spi;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Reads the structures of a reference database through a session of its catalog login, which has no data rights
 * (ADR-206), for the checks of a write before it is buffered (ADR-208).
 */
public interface StructureCatalog {

    /**
     * @param session a session of the catalog login
     * @param schema  the schema
     * @return whether the schema exists
     * @throws ProviderException when the database cannot answer
     */
    boolean schemaExists(ProviderSession session, String schema) throws ProviderException;

    /**
     * @param session a session of the catalog login
     * @param schema  the relation's schema
     * @param name    the relation's name
     * @return the relation with its columns, or empty when the schema has no relation of that name
     * @throws ProviderException when the database cannot answer
     */
    Optional<RelationStructure> relation(ProviderSession session, String schema, String name) throws ProviderException;

    /**
     * @param session a session of the catalog login
     * @param schema  the functions' schema
     * @param name    the functions' name
     * @return the arities of every function of that name in the schema; empty when there is none
     * @throws ProviderException when the database cannot answer
     */
    List<FunctionArity> functions(ProviderSession session, String schema, String name) throws ProviderException;

    /**
     * @param session a session of the catalog login
     * @param schema  the type's schema
     * @param name    the type's name
     * @return whether the schema has a type of that name, which a call with one argument may convert to
     * @throws ProviderException when the database cannot answer
     */
    boolean typeExists(ProviderSession session, String schema, String name) throws ProviderException;

    /**
     * A relation and its columns.
     *
     * @param schema            its schema
     * @param name              its name
     * @param columns           the names of its columns
     * @param compositeColumns  the columns whose values have fields, which a call with one argument may select
     */
    record RelationStructure(String schema, String name, Set<String> columns, Set<String> compositeColumns) {
        /** Copies the columns. */
        public RelationStructure {
            columns = Set.copyOf(columns);
            compositeColumns = Set.copyOf(compositeColumns);
        }
    }

    /**
     * How many arguments a function takes.
     *
     * @param arguments its parameters
     * @param defaults  how many of them have a default
     * @param variadic  whether its last parameter is {@code VARIADIC}
     */
    record FunctionArity(int arguments, int defaults, boolean variadic) {
        /**
         * @param count the number of arguments of a call
         * @return whether the function accepts that many arguments
         */
        public boolean accepts(final int count) {
            final int required = this.arguments - this.defaults;
            return count >= required && (this.variadic || count <= this.arguments);
        }
    }
}

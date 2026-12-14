package io.github.skyglass.ddc.gateway.writeintake.domain;

import java.util.List;
import java.util.Optional;
import io.github.skyglass.ddc.database.spi.StructureCatalog.ColumnType;
import io.github.skyglass.ddc.database.spi.StructureCatalog.FunctionArity;
import io.github.skyglass.ddc.database.spi.StructureCatalog.RelationStructure;
import io.github.skyglass.ddc.database.spi.StructureCatalog.TypeAssignments;

/** The structures of one reference database, as the checks of a write read them (ADR-208). */
public interface StructureView {

    /**
     * @param schema the relation's schema
     * @param name   the relation's name
     * @return the relation with its columns
     */
    StructureLookup<RelationStructure> relation(String schema, String name);

    /**
     * @param schema the functions' schema
     * @param name   the functions' name
     * @return the arities of every function of that name in the schema; missing when there is none
     */
    StructureLookup<List<FunctionArity>> functions(String schema, String name);

    /**
     * @param schema the type's schema
     * @param name   the type's name
     * @return found when the schema has a type of that name
     */
    StructureLookup<Boolean> type(String schema, String name);

    /** @return which types the database assigns to which in a write */
    StructureLookup<TypeAssignments> assignments();

    /**
     * @param column  the type of a column
     * @param literal a literal's text
     * @return the SQLSTATE with which the database certainly refuses the literal for the column; empty otherwise
     */
    Optional<String> literalRefusal(ColumnType column, String literal);
}

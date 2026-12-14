package io.github.skyglass.ddc.gateway.writeintake.domain;

import java.util.List;
import io.github.skyglass.ddc.database.spi.StructureCatalog.FunctionArity;
import io.github.skyglass.ddc.database.spi.StructureCatalog.RelationStructure;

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
}

package io.github.skyglass.ddc.gateway.intake.application.port;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jmolecules.architecture.hexagonal.Port;

import io.github.skyglass.ddc.gateway.intake.domain.SchemaConfiguration;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaDeclaration;

/**
 * The schema configurations in the configuration database, read by every transaction with no cache, so a change
 * routes the next statement on every instance (ADR-52, ADR-173).
 */
@Port
public interface SchemaConfigurations {
    /**
     * @param schemas the schemas to look up, at least one
     * @return the configuration of each schema that has one, by schema
     */
    Map<String, SchemaConfiguration> find(Set<String> schemas);

    /**
     * Saves a schema's configuration and records the change in its audit, in one statement.
     *
     * @param configuration the configuration
     * @param changedBy     who changed it
     */
    void save(SchemaConfiguration configuration, String changedBy);

    /**
     * Declares a schema, with its audit row, in one statement, unless it is declared already.
     *
     * @param configuration how the gateway treats the schema
     * @param declaredBy    the role that declares it
     * @return whether it was declared; {@code false} when another declaration came first
     */
    boolean declare(SchemaConfiguration configuration, String declaredBy);

    /**
     * Ends a schema's declaration, with its audit row, in one statement.
     *
     * @param schema  the schema
     * @param endedBy the role that ends it
     * @return whether a declaration ended; {@code false} when there was none
     */
    boolean end(String schema, String endedBy);

    /** @return every declaration, by schema name */
    List<SchemaDeclaration> all();
}

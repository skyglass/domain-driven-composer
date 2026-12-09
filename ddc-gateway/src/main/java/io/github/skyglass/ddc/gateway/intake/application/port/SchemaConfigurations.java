package io.github.skyglass.ddc.gateway.intake.application.port;

import java.util.Map;
import java.util.Set;

import org.jmolecules.architecture.hexagonal.Port;

import io.github.skyglass.ddc.gateway.intake.domain.SchemaConfiguration;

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
}

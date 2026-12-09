package io.github.skyglass.ddc.gateway.intake.domain;

import java.util.Objects;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * How the gateway treats one schema: its mode and the reference database it lives on.
 *
 * @param schema    the schema's name, as PostgreSQL folds it
 * @param mode      how the gateway treats it
 * @param reference the name of its reference database
 */
@ValueObject
public record SchemaConfiguration(String schema, SchemaMode mode, String reference) {

    /** Refuses a configuration without a schema, mode, or reference. */
    public SchemaConfiguration {
        Objects.requireNonNull(schema, "schema");
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(reference, "reference");
    }
}

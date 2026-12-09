package io.github.skyglass.ddc.gateway.intake.domain;

import java.time.Instant;
import java.util.Objects;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * A schema's declaration: how the gateway treats it, who declared it, and when (ADR-173).
 *
 * @param configuration how the gateway treats the schema
 * @param declaredBy    the role that declared it
 * @param declaredAt    when it was declared
 */
@ValueObject
public record SchemaDeclaration(SchemaConfiguration configuration, String declaredBy, Instant declaredAt) {
    /** Refuses a declaration without its configuration, role, or time. */
    public SchemaDeclaration {
        Objects.requireNonNull(configuration, "configuration");
        Objects.requireNonNull(declaredBy, "declaredBy");
        Objects.requireNonNull(declaredAt, "declaredAt");
    }
}

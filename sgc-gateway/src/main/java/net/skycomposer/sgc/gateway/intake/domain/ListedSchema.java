package net.skycomposer.sgc.gateway.intake.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * A schema declaration as {@code SHOW GATEWAY SCHEMAS} shows it to one client (ADR-173).
 *
 * @param configuration how the gateway treats the schema
 * @param declaredBy    the role that declared it, only when that is the client's role
 * @param declaredAt    when it was declared
 */
@ValueObject
public record ListedSchema(SchemaConfiguration configuration, Optional<String> declaredBy, Instant declaredAt) {
    /** Refuses a listed schema without its configuration or time. */
    public ListedSchema {
        Objects.requireNonNull(configuration, "configuration");
        Objects.requireNonNull(declaredBy, "declaredBy");
        Objects.requireNonNull(declaredAt, "declaredAt");
    }
}

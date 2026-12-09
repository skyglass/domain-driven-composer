package io.github.skyglass.ddc.gateway.intake.domain;

import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.annotation.ValueObject;

/** One of the gateway's own statements, recognized by its grammar and never sent to the database (ADR-66). */
public sealed interface GatewayStatement {
    /**
     * {@code CREATE GATEWAY SCHEMA <schema> [USING <database> AT <reference>]}.
     *
     * @param schema    the schema, as the database folds its name
     * @param database  the database the statement names, if any
     * @param reference the reference the statement names, if any
     */
    @ValueObject
    record Declare(String schema, Optional<String> database, Optional<String> reference) implements GatewayStatement {
        /** Refuses a declaration without a schema. */
        public Declare {
            Objects.requireNonNull(schema, "schema");
            Objects.requireNonNull(database, "database");
            Objects.requireNonNull(reference, "reference");
        }
    }

    /**
     * {@code DROP GATEWAY SCHEMA <schema>}.
     *
     * @param schema the schema, as the database folds its name
     */
    @ValueObject
    record EndDeclaration(String schema) implements GatewayStatement {
        /** Refuses an end without a schema. */
        public EndDeclaration {
            Objects.requireNonNull(schema, "schema");
        }
    }

    /** {@code SHOW GATEWAY SCHEMAS}. */
    @ValueObject
    record ListDeclarations() implements GatewayStatement {
    }
}

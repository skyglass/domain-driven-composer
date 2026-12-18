package net.skycomposer.sgc.gateway.intake.domain;

import java.util.Objects;

import org.jmolecules.ddd.annotation.ValueObject;

/** One of the gateway's own statements, recognized by its grammar and never sent to the database (ADR-66). */
public sealed interface GatewayStatement {
    /**
     * A removed declaration statement, {@code CREATE GATEWAY SCHEMA} or {@code DROP GATEWAY SCHEMA}: a schema needs no
     * declaration, so it is recognized only to be refused (ADR-173).
     *
     * @param statement the removed statement's keywords, such as {@code CREATE GATEWAY SCHEMA}
     */
    @ValueObject
    record Removed(String statement) implements GatewayStatement {
        /** Refuses a removed statement without its keywords. */
        public Removed {
            Objects.requireNonNull(statement, "statement");
        }
    }

    /** {@code SHOW GATEWAY SCHEMAS}. */
    @ValueObject
    record ListDeclarations() implements GatewayStatement {
    }

    /**
     * {@code SHOW GATEWAY OUTCOME '<transaction ID or idempotency key>' [WAIT '<interval>']}.
     *
     * @param asked   the transaction ID or idempotency key
     * @param waitFor the wait, as the client wrote it; empty for none
     */
    @ValueObject
    record ShowOutcome(String asked, java.util.Optional<String> waitFor) implements GatewayStatement {
        /** Validates the statement. */
        public ShowOutcome {
            Objects.requireNonNull(asked, "asked");
            Objects.requireNonNull(waitFor, "waitFor");
        }
    }
}

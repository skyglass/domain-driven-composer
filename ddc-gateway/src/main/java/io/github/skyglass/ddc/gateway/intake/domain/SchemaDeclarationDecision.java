package io.github.skyglass.ddc.gateway.intake.domain;

/** What a gateway statement that declares a schema, or ends its declaration, does (ADR-173). */
public sealed interface SchemaDeclarationDecision {
    /**
     * The statement is refused, and nothing is written.
     *
     * @param refusal why
     */
    record Refused(Refusal refusal) implements SchemaDeclarationDecision {
    }

    /**
     * The schema is declared, after it is created in the client's own session when it does not exist yet.
     *
     * @param configuration how the gateway treats the schema
     * @param createFirst   whether the schema is created first
     * @param declaredBy    the session's role
     */
    record Declare(SchemaConfiguration configuration, boolean createFirst, String declaredBy)
            implements SchemaDeclarationDecision {
    }

    /**
     * The schema's declaration ends.
     *
     * @param schema  the schema
     * @param endedBy the session's role
     */
    record End(String schema, String endedBy) implements SchemaDeclarationDecision {
    }
}
